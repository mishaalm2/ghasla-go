package com.ghaslago.service;

import com.ghaslago.domain.*;
import com.ghaslago.repository.OrderRepository;
import com.ghaslago.security.AuthUser;
import com.ghaslago.service.handoff.TagMatcher;
import com.ghaslago.web.ApiException;
import com.ghaslago.web.Dtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.EnumSet;
import java.util.List;

/** Intake, readiness and failed-return check-in for the staff's own laundry (FR-06, FR-07). */
@Service
public class LaundryService {

    private final OrderRepository orders;
    private final OrderSupport support;
    private final ViewMapper views;
    private final EventRecorder recorder;
    private final SecureRandom random = new SecureRandom();

    public LaundryService(OrderRepository orders, OrderSupport support, ViewMapper views, EventRecorder recorder) {
        this.orders = orders;
        this.support = support;
        this.views = views;
        this.recorder = recorder;
    }

    @Transactional(readOnly = true)
    public List<LaundryOrderView> orders(AuthUser auth) {
        User staff = support.user(auth);
        return orders.findByProviderIdAndStatusInOrderByCreatedAtDesc(staff.getProvider().getId(),
                        EnumSet.complementOf(EnumSet.of(OrderStatus.CANCELLED))).stream()
                .map(views::laundry).toList();
    }

    @Transactional
    public HandoffResult intake(AuthUser auth, String reference, TagsRequest r) {
        Order order = ownOrder(auth, reference);
        User staff = support.user(auth);
        if (recorder.isReplay(r.eventId(), order, staff, EventType.INTAKE_CONFIRMED)) {
            return HandoffResult.of(order, true);
        }
        OrderSupport.requireStatus(order, OrderStatus.COLLECTED);
        OrderSupport.requireNoHold(order);
        List<String> tags = TagMatcher.normalize(r.tags());
        TagMatcher.requireExactMatch(support.tags(order), tags);
        Trip trip = support.openTrip(order);
        order.moveTo(OrderStatus.AT_LAUNDRY);
        if (trip != null) trip.close(TripStatus.COMPLETED, null);
        recorder.record(r.eventId(), order, trip, EventType.INTAKE_CONFIRMED, staff, tags, OrderStatus.COLLECTED, null);
        return HandoffResult.of(order, false);
    }

    @Transactional
    public HandoffResult ready(AuthUser auth, String reference, ReadyRequest r) {
        Order order = ownOrder(auth, reference);
        User staff = support.user(auth);
        if (recorder.isReplay(r.eventId(), order, staff, EventType.READY_FOR_RETURN)) {
            return HandoffResult.of(order, true);
        }
        OrderSupport.requireStatus(order, OrderStatus.AT_LAUNDRY);
        OrderSupport.requireNoHold(order);
        if (!(r.washed() && r.dried() && r.folded() && r.packed())) {
            throw ApiException.badRequest("CHECKLIST", "Confirm wash, dry, fold and pack before marking ready.");
        }
        order.moveTo(OrderStatus.READY_FOR_RETURN);
        order.setReturnCode(String.format("%06d", random.nextInt(1_000_000)));
        recorder.record(r.eventId(), order, null, EventType.READY_FOR_RETURN, staff, support.tags(order),
                OrderStatus.AT_LAUNDRY, null);
        return HandoffResult.of(order, false);
    }

    /** After a failed return the laundry scans the bags back in, which closes the failed trip. */
    @Transactional
    public HandoffResult checkIn(AuthUser auth, String reference, TagsRequest r) {
        Order order = ownOrder(auth, reference);
        User staff = support.user(auth);
        if (recorder.isReplay(r.eventId(), order, staff, EventType.RETURNED_TO_LAUNDRY)) {
            return HandoffResult.of(order, true);
        }
        OrderSupport.requireStatus(order, OrderStatus.OUT_FOR_RETURN);
        OrderSupport.requireNoHold(order);
        Trip trip = support.openTrip(order);
        if (trip == null || trip.getStatus() != TripStatus.RETURNING_TO_LAUNDRY) {
            throw ApiException.conflict("STALE_TRANSITION", "The driver has not reported a failed return.");
        }
        List<String> tags = TagMatcher.normalize(r.tags());
        TagMatcher.requireExactMatch(support.tags(order), tags);
        order.moveTo(OrderStatus.READY_FOR_RETURN);
        trip.close(TripStatus.FAILED, trip.getFailureReason());
        recorder.record(r.eventId(), order, trip, EventType.RETURNED_TO_LAUNDRY, staff, tags,
                OrderStatus.OUT_FOR_RETURN, null);
        return HandoffResult.of(order, false);
    }

    @Transactional
    public HandoffResult reportMismatch(AuthUser auth, String reference, ReportRequest r) {
        Order order = ownOrder(auth, reference);
        User staff = support.user(auth);
        if (recorder.isReplay(r.eventId(), order, staff, EventType.MISMATCH_REPORTED)) {
            return HandoffResult.of(order, true);
        }
        if (order.getStatus().isClosed()) {
            throw ApiException.conflict("STALE_TRANSITION", "The order is closed.");
        }
        order.setHoldReason(r.reason().trim());
        recorder.record(r.eventId(), order, support.openTrip(order), EventType.MISMATCH_REPORTED, staff, null,
                order.getStatus(), r.reason().trim());
        return HandoffResult.of(order, false);
    }

    /** A partner shop account cannot open another provider's order (Assignment 3, A3). */
    private Order ownOrder(AuthUser auth, String reference) {
        User staff = support.user(auth);
        Order order = support.lockOrder(reference);
        if (staff.getProvider() == null || !order.getProvider().getId().equals(staff.getProvider().getId())) {
            throw ApiException.forbidden();
        }
        return order;
    }
}
