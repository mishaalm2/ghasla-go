package com.ghaslago.service;

import com.ghaslago.domain.*;
import com.ghaslago.repository.*;
import com.ghaslago.security.AuthUser;
import com.ghaslago.service.validation.AddressPolicy;
import com.ghaslago.web.ApiException;
import com.ghaslago.web.Dtos.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Customer booking, tracking and cancellation (FR-03, FR-04). */
@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);
    private static final String REFERENCE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final OrderRepository orders;
    private final ProviderRepository providers;
    private final PickupSlotRepository slots;
    private final TripRepository trips;
    private final OrderSupport support;
    private final ViewMapper views;
    private final EventRecorder recorder;
    private final AddressPolicy addressPolicy;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final SecureRandom random = new SecureRandom();

    public BookingService(OrderRepository orders, ProviderRepository providers, PickupSlotRepository slots,
                          TripRepository trips, OrderSupport support, ViewMapper views, EventRecorder recorder,
                          AddressPolicy addressPolicy, Clock clock, PlatformTransactionManager txm) {
        this.orders = orders;
        this.providers = providers;
        this.slots = slots;
        this.trips = trips;
        this.support = support;
        this.views = views;
        this.recorder = recorder;
        this.addressPolicy = addressPolicy;
        this.clock = clock;
        this.tx = new TransactionTemplate(txm);
    }

    /**
     * Reserving the slot and creating the order happen in one transaction: if anything fails,
     * both roll back. A repeated request ID returns the original order.
     */
    public CustomerOrderView book(AuthUser auth, BookingRequest r) {
        try {
            return tx.execute(status -> create(auth, r));
        } catch (DataIntegrityViolationException e) {
            // Two identical submissions raced; the unique key let only one commit.
            return tx.execute(status -> orders.findByCustomerIdAndRequestId(auth.id(), r.requestId())
                    .map(views::customer)
                    .orElseThrow(() -> e));
        }
    }

    private CustomerOrderView create(AuthUser auth, BookingRequest r) {
        Order existing = orders.findByCustomerIdAndRequestId(auth.id(), r.requestId()).orElse(null);
        if (existing != null) {
            log.info("Booking retry: requestId={} returned order={}", r.requestId(), existing.getReference());
            return views.customer(existing);
        }
        User customer = support.user(auth);
        if (customer.getDeletionRequestedAt() != null) {
            throw ApiException.conflict("DELETION_PENDING", "Account deletion was requested; new bookings are closed.");
        }
        Provider provider = providers.findById(r.providerId()).filter(Provider::isActive)
                .orElseThrow(() -> ApiException.notFound("Laundry"));
        if (r.bagCount() > provider.getBagLimit()) {
            throw ApiException.badRequest("BAG_LIMIT",
                    "This laundry accepts 1 to " + provider.getBagLimit() + " bags per order.");
        }
        String district = addressPolicy.requireInPilotZone(r.city(), r.district(), r.street());
        PickupSlot slot = reserve(r.slotId(), provider);

        String address = "Building " + r.buildingNumber().trim() + ", " + r.street().trim();
        Order order = orders.save(new Order(newReference(), customer, provider, slot, address, district,
                r.notes() == null || r.notes().isBlank() ? null : r.notes().trim(),
                r.bagCount(), provider.getPricePerBag(), r.requestId()));
        recorder.record(UUID.randomUUID().toString(), order, null, EventType.BOOKED, customer, null, null, null);
        log.info("Booking saved: requestId={} order={}", r.requestId(), order.getReference());
        return views.customer(order);
    }

    /** Also used by dispatch when rescheduling a missed pickup. */
    PickupSlot reserve(Long slotId, Provider provider) {
        PickupSlot slot = slots.findById(slotId).orElseThrow(() -> ApiException.notFound("Pickup window"));
        if (!slot.getProvider().getId().equals(provider.getId()) || !slot.getStartsAt().isAfter(LocalDateTime.now(clock))) {
            throw ApiException.badRequest("BAD_SLOT", "Choose an available pickup window of this laundry.");
        }
        if (slots.reserve(slot.getId()) == 0) {
            throw ApiException.conflict("SLOT_FULL", "That pickup window was just taken. Choose another.");
        }
        return slot;
    }

    @Transactional(readOnly = true)
    public List<CustomerOrderView> myOrders(AuthUser auth) {
        return orders.findByCustomerIdOrderByCreatedAtDesc(auth.id()).stream().map(views::customer).toList();
    }

    @Transactional(readOnly = true)
    public CustomerOrderView myOrder(AuthUser auth, String reference) {
        Order order = support.order(reference);
        requireOwner(order, auth);
        return views.customer(order);
    }

    @Transactional
    public CustomerOrderView cancel(AuthUser auth, String reference) {
        Order order = support.lockOrder(reference);
        requireOwner(order, auth);
        if (order.getStatus() != OrderStatus.CANCELLED) {
            cancelBooked(order, support.user(auth));
        }
        return views.customer(order);
    }

    /** Releases the slot and closes any assignment. Allowed only before collection. */
    void cancelBooked(Order order, User actor) {
        OrderSupport.requireStatus(order, OrderStatus.BOOKED);
        Trip trip = support.openTrip(order);
        if (trip != null) {
            trip.close(TripStatus.CANCELLED, "Order cancelled");
            trips.save(trip);
        }
        order.moveTo(OrderStatus.CANCELLED);
        recorder.record(null, order, trip, EventType.CANCELLED, actor, null, OrderStatus.BOOKED, null);
        slots.release(order.getSlot().getId());
    }

    private void requireOwner(Order order, AuthUser auth) {
        if (!order.getCustomer().getId().equals(auth.id())) {
            throw ApiException.forbidden();
        }
    }

    private String newReference() {
        String ref;
        do {
            StringBuilder b = new StringBuilder("GG-");
            for (int i = 0; i < 6; i++) b.append(REFERENCE_ALPHABET.charAt(random.nextInt(REFERENCE_ALPHABET.length())));
            ref = b.toString();
        } while (orders.existsByReference(ref));
        return ref;
    }
}
