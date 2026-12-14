package com.ghaslago.service;

import com.ghaslago.domain.*;
import com.ghaslago.repository.*;
import com.ghaslago.security.AuthUser;
import com.ghaslago.web.ApiException;
import com.ghaslago.web.Dtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;

/** Trip assignment, incidents and rescheduling (FR-05, FR-10). Dispatch never sees return codes. */
@Service
public class DispatchService {

    private final OrderRepository orders;
    private final UserRepository users;
    private final TripRepository trips;
    private final PickupSlotRepository slots;
    private final OrderSupport support;
    private final ViewMapper views;
    private final EventRecorder recorder;
    private final BookingService booking;

    public DispatchService(OrderRepository orders, UserRepository users, TripRepository trips,
                           PickupSlotRepository slots, OrderSupport support, ViewMapper views,
                           EventRecorder recorder, BookingService booking) {
        this.orders = orders;
        this.users = users;
        this.trips = trips;
        this.slots = slots;
        this.support = support;
        this.views = views;
        this.recorder = recorder;
        this.booking = booking;
    }

    @Transactional(readOnly = true)
    public List<DispatchOrderView> activeOrders() {
        return orders.findByStatusInOrderByCreatedAtDesc(
                        EnumSet.complementOf(EnumSet.of(OrderStatus.DELIVERED, OrderStatus.CANCELLED)))
                .stream().map(views::dispatch).toList();
    }

    @Transactional(readOnly = true)
    public List<DriverView> drivers() {
        return users.findByRoleAndEnabledTrueOrderByFullName(Role.DRIVER).stream()
                .map(d -> new DriverView(d.getId(), d.getFullName(),
                        !trips.existsByDriverIdAndStatusIn(d.getId(), TripStatus.OPEN)))
                .toList();
    }

    /** Assigns or reassigns the leg that matches the order state. */
    @Transactional
    public DispatchOrderView assign(AuthUser auth, String reference, AssignRequest r) {
        Order order = support.lockOrder(reference);
        TripLeg leg = switch (order.getStatus()) {
            case BOOKED -> TripLeg.PICKUP;
            case READY_FOR_RETURN -> TripLeg.RETURN;
            default -> throw ApiException.conflict("STALE_TRANSITION",
                    "A driver can be assigned only while Booked or Ready for return.");
        };
        User driver = users.findByIdForUpdate(r.driverId())
                .filter(u -> u.getRole() == Role.DRIVER && u.isEnabled())
                .orElseThrow(() -> ApiException.notFound("Driver"));
        Trip current = support.openTrip(order);
        if (current != null && current.getDriver().getId().equals(driver.getId())) {
            return views.dispatch(order);
        }
        if (current != null && current.getStatus() != TripStatus.ASSIGNED) {
            throw ApiException.conflict("CUSTODY_STARTED", "The driver already holds the bags; reassignment is blocked.");
        }
        if (trips.existsByDriverIdAndStatusIn(driver.getId(), TripStatus.OPEN)) {
            throw ApiException.conflict("DRIVER_BUSY", "This driver already has an open trip.");
        }
        boolean reassigned = current != null;
        if (reassigned) {
            current.close(TripStatus.CANCELLED, "Reassigned");
        }
        Trip trip = trips.save(new Trip(order, leg, driver));
        EventType type = leg == TripLeg.PICKUP
                ? (reassigned ? EventType.PICKUP_REASSIGNED : EventType.PICKUP_ASSIGNED)
                : (reassigned ? EventType.RETURN_REASSIGNED : EventType.RETURN_ASSIGNED);
        recorder.record(null, order, trip, type, support.user(auth), null, order.getStatus(), driver.getFullName());
        return views.dispatch(order);
    }

    /** New slot agreed with the customer after a missed pickup. */
    @Transactional
    public DispatchOrderView reschedule(AuthUser auth, String reference, RescheduleRequest r) {
        Order order = support.lockOrder(reference);
        OrderSupport.requireStatus(order, OrderStatus.BOOKED);
        if (order.getSlot().getId().equals(r.slotId())) {
            return views.dispatch(order);
        }
        Long oldSlot = order.getSlot().getId();
        Trip trip = support.openTrip(order);
        if (trip != null) trip.close(TripStatus.CANCELLED, "Rescheduled");
        order.setSlot(booking.reserve(r.slotId(), order.getProvider()));
        slots.release(oldSlot);
        recorder.record(null, order, trip, EventType.RESCHEDULED, support.user(auth), null, order.getStatus(), null);
        return views.dispatch(order);
    }

    @Transactional
    public DispatchOrderView cancel(AuthUser auth, String reference) {
        Order order = support.lockOrder(reference);
        booking.cancelBooked(order, support.user(auth));
        return views.dispatch(order);
    }

    @Transactional
    public DispatchOrderView resetCode(AuthUser auth, String reference) {
        Order order = support.lockOrder(reference);
        order.setCodeLocked(false);
        order.setCodeFailedAttempts(0);
        recorder.record(null, order, support.openTrip(order), EventType.CODE_RESET, support.user(auth), null,
                order.getStatus(), null);
        return views.dispatch(order);
    }

    @Transactional
    public DispatchOrderView resolveIncident(AuthUser auth, String reference) {
        Order order = support.lockOrder(reference);
        if (order.getHoldReason() != null) {
            order.setHoldReason(null);
            recorder.record(null, order, support.openTrip(order), EventType.INCIDENT_RESOLVED, support.user(auth),
                    null, order.getStatus(), null);
        }
        return views.dispatch(order);
    }
}
