package com.ghaslago.service;

import com.ghaslago.config.AppProperties;
import com.ghaslago.domain.*;
import com.ghaslago.repository.*;
import com.ghaslago.security.AuthUser;
import com.ghaslago.service.handoff.*;
import com.ghaslago.web.ApiException;
import com.ghaslago.web.Dtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Driver job list and custody handoffs (FR-06, FR-07, FR-08, FR-10). */
@Service
public class DriverService {

    private final TripRepository trips;
    private final BagRepository bags;
    private final OrderSupport support;
    private final ViewMapper views;
    private final EventRecorder recorder;
    private final AppProperties props;

    public DriverService(TripRepository trips, BagRepository bags, OrderSupport support, ViewMapper views,
                         EventRecorder recorder, AppProperties props) {
        this.trips = trips;
        this.bags = bags;
        this.support = support;
        this.views = views;
        this.recorder = recorder;
        this.props = props;
    }

    /** Closed trips are never returned, so their addresses leave the driver's view (NFR-03). */
    @Transactional(readOnly = true)
    public List<DriverJobView> jobs(AuthUser auth) {
        return trips.findByDriverIdAndStatusInOrderByCreatedAt(auth.id(), TripStatus.OPEN).stream()
                .map(views::driver).toList();
    }

    /** Live mismatch feedback before the driver can confirm. Changes nothing. */
    @Transactional(readOnly = true)
    public TagCheck checkTags(AuthUser auth, Long tripId, CheckTagsRequest r) {
        Trip trip = ownTrip(auth, tripId);
        requireOpen(trip);
        List<String> scanned = TagMatcher.normalize(r.tags());
        List<String> expected = support.tags(trip.getOrder());
        if (expected.isEmpty()) {
            // First pickup: tags are new, so any unused tag is acceptable up to the bag count.
            boolean used = !scanned.isEmpty() && bags.existsByTagIn(scanned);
            int missing = Math.max(0, trip.getOrder().getBagCount() - scanned.size());
            boolean complete = !used && scanned.size() == trip.getOrder().getBagCount();
            return new TagCheck(used ? List.of() : scanned, used ? scanned : List.of(), missing, complete);
        }
        return TagMatcher.compare(expected, scanned);
    }

    @Transactional
    public HandoffResult collect(AuthUser auth, Long tripId, TagsRequest r) {
        Trip trip = ownTrip(auth, tripId);
        Order order = lock(trip);
        User driver = support.user(auth);
        if (recorder.isReplay(r.eventId(), order, driver, EventType.COLLECTED, EventType.OUT_FOR_RETURN)) {
            return HandoffResult.of(order, true);
        }
        requireOpen(trip);
        if (trip.getStatus() != TripStatus.ASSIGNED) {
            throw ApiException.conflict("STALE_TRANSITION", "Bags on this trip were already collected.");
        }
        OrderSupport.requireNoHold(order);
        List<String> tags = TagMatcher.normalize(r.tags());
        OrderStatus from = order.getStatus();

        if (trip.getLeg() == TripLeg.PICKUP) {
            OrderSupport.requireStatus(order, OrderStatus.BOOKED);
            if (tags.size() != order.getBagCount()) {
                throw ApiException.conflict("TAG_COUNT", "This order has " + order.getBagCount() + " bag(s).");
            }
            if (bags.existsByTagIn(tags)) {
                throw ApiException.conflict("TAG_IN_USE", "A scanned tag is already used on another bag.");
            }
            tags.forEach(t -> bags.save(new Bag(order, t)));
            order.moveTo(OrderStatus.COLLECTED);
            trip.takeCustody();
            recorder.record(r.eventId(), order, trip, EventType.COLLECTED, driver, tags, from, null);
        } else {
            OrderSupport.requireStatus(order, OrderStatus.READY_FOR_RETURN);
            TagMatcher.requireExactMatch(support.tags(order), tags);
            order.moveTo(OrderStatus.OUT_FOR_RETURN);
            trip.takeCustody();
            recorder.record(r.eventId(), order, trip, EventType.OUT_FOR_RETURN, driver, tags, from, null);
        }
        return HandoffResult.of(order, false);
    }

    /**
     * Door delivery. The three checks are separate (tags, code, cash); the status change and its
     * event are saved in the same transaction. A wrong code still commits the attempt counter.
     */
    @Transactional(noRollbackFor = InvalidReturnCodeException.class)
    public HandoffResult deliver(AuthUser auth, Long tripId, DeliverRequest r) {
        Trip trip = ownTrip(auth, tripId);
        Order order = lock(trip);
        User driver = support.user(auth);
        if (recorder.isReplay(r.eventId(), order, driver, EventType.DELIVERED)) {
            return HandoffResult.of(order, true);
        }
        requireOpen(trip);
        if (trip.getLeg() != TripLeg.RETURN || trip.getStatus() != TripStatus.IN_CUSTODY) {
            throw ApiException.conflict("STALE_TRANSITION", "Collect the bags from the laundry first.");
        }
        OrderSupport.requireStatus(order, OrderStatus.OUT_FOR_RETURN);
        OrderSupport.requireNoHold(order);
        List<String> tags = TagMatcher.normalize(r.tags());

        TagMatcher.requireExactMatch(support.tags(order), tags);
        CashConfirmation.requireConfirmed(r.cashCollected());
        boolean wasLocked = order.isCodeLocked();
        try {
            ReturnCodeVerifier.requireValidCode(order, r.code(), props.maxCodeAttempts());
        } catch (InvalidReturnCodeException e) {
            if (order.isCodeLocked() && !wasLocked) {
                recorder.record(null, order, trip, EventType.CODE_LOCKED, driver, null, order.getStatus(), null);
            }
            throw e;
        }

        order.setCashCollected(true);
        order.setReturnCode(null);
        order.moveTo(OrderStatus.DELIVERED);
        trip.close(TripStatus.COMPLETED, null);
        recorder.record(r.eventId(), order, trip, EventType.DELIVERED, driver, tags,
                OrderStatus.OUT_FOR_RETURN, "Cash collected: " + order.getTotal() + " SAR");
        return HandoffResult.of(order, false);
    }

    /** Failed attempt. After custody of a return, the driver stays responsible until check-in. */
    @Transactional
    public HandoffResult fail(AuthUser auth, Long tripId, ReportRequest r) {
        Trip trip = ownTrip(auth, tripId);
        Order order = lock(trip);
        User driver = support.user(auth);
        if (recorder.isReplay(r.eventId(), order, driver, EventType.PICKUP_FAILED, EventType.RETURN_FAILED)) {
            return HandoffResult.of(order, true);
        }
        requireOpen(trip);
        String reason = r.reason().trim();
        if (trip.getLeg() == TripLeg.PICKUP) {
            if (trip.getStatus() != TripStatus.ASSIGNED) {
                throw ApiException.conflict("STALE_TRANSITION", "The pickup already happened.");
            }
            trip.close(TripStatus.FAILED, reason);
            recorder.record(r.eventId(), order, trip, EventType.PICKUP_FAILED, driver, null, order.getStatus(), reason);
        } else {
            if (trip.getStatus() == TripStatus.RETURNING_TO_LAUNDRY) {
                throw ApiException.conflict("STALE_TRANSITION", "This attempt is already recorded.");
            }
            if (trip.getStatus() == TripStatus.IN_CUSTODY) {
                trip.markReturningToLaundry(reason);
            } else {
                trip.close(TripStatus.FAILED, reason);
            }
            recorder.record(r.eventId(), order, trip, EventType.RETURN_FAILED, driver, null, order.getStatus(), reason);
        }
        return HandoffResult.of(order, false);
    }

    @Transactional
    public HandoffResult reportMismatch(AuthUser auth, Long tripId, ReportRequest r) {
        Trip trip = ownTrip(auth, tripId);
        Order order = lock(trip);
        User driver = support.user(auth);
        if (recorder.isReplay(r.eventId(), order, driver, EventType.MISMATCH_REPORTED)) {
            return HandoffResult.of(order, true);
        }
        requireOpen(trip);
        order.setHoldReason(r.reason().trim());
        recorder.record(r.eventId(), order, trip, EventType.MISMATCH_REPORTED, driver, null, order.getStatus(),
                r.reason().trim());
        return HandoffResult.of(order, false);
    }

    /** A driver may only touch trips assigned to them. */
    private Trip ownTrip(AuthUser auth, Long tripId) {
        Trip trip = trips.findById(tripId).orElseThrow(ApiException::forbidden);
        if (!trip.getDriver().getId().equals(auth.id()) || trip.getStatus() == TripStatus.CANCELLED) {
            throw ApiException.forbidden();
        }
        return trip;
    }

    private Order lock(Trip trip) {
        return support.lockOrder(trip.getOrder().getReference());
    }

    private void requireOpen(Trip trip) {
        if (!trip.getStatus().isOpen()) {
            throw ApiException.conflict("STALE_TRANSITION", "This trip is closed.");
        }
    }
}
