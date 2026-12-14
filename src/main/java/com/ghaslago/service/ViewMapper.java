package com.ghaslago.service;

import com.ghaslago.domain.*;
import com.ghaslago.repository.OrderEventRepository;
import com.ghaslago.web.Dtos.*;
import org.springframework.stereotype.Component;

import java.util.List;

/** Builds the role specific views. What a role may not see is simply never copied. */
@Component
public class ViewMapper {

    private final OrderEventRepository events;
    private final OrderSupport support;

    public ViewMapper(OrderEventRepository events, OrderSupport support) {
        this.events = events;
        this.support = support;
    }

    public CustomerOrderView customer(Order o) {
        boolean codeVisible = o.getStatus() == OrderStatus.READY_FOR_RETURN
                || o.getStatus() == OrderStatus.OUT_FOR_RETURN;
        List<TimelineEntry> timeline = events.findByOrderIdOrderById(o.getId()).stream()
                .filter(e -> e.getType().customerVisible())
                .map(e -> new TimelineEntry(e.getType(), e.getType().label(), e.getCreatedAt()))
                .toList();
        return new CustomerOrderView(o.getReference(), o.getStatus(), o.getStatus().label(),
                o.getProvider().getId(), o.getProvider().getName(), o.getProvider().getType(),
                o.getSlot().getStartsAt(), o.getSlot().getEndsAt(), o.getBagCount(), o.getPricePerBag(),
                o.getTotal(), o.getAddressLine(), o.getDistrict(), codeVisible ? o.getReturnCode() : null,
                o.isCodeLocked(), o.getStatus() == OrderStatus.BOOKED, o.getCreatedAt(), support.tags(o), timeline);
    }

    public LaundryOrderView laundry(Order o) {
        Trip trip = support.openTrip(o);
        boolean returning = trip != null && trip.getStatus() == TripStatus.RETURNING_TO_LAUNDRY;
        return new LaundryOrderView(o.getReference(), o.getStatus(), o.getStatus().label(), o.getBagCount(),
                support.tags(o), o.getSlot().getStartsAt(), o.getSlot().getEndsAt(), returning,
                o.getHoldReason(), o.getUpdatedAt());
    }

    public DispatchOrderView dispatch(Order o) {
        Trip t = support.openTrip(o);
        TripView trip = t == null ? null : new TripView(t.getId(), t.getLeg(), t.getStatus(),
                t.getDriver().getId(), t.getDriver().getFullName(), t.getFailureReason());
        List<EventView> history = events.findByOrderIdOrderById(o.getId()).stream()
                .map(e -> new EventView(e.getType(), e.getType().label(), e.getCreatedAt(),
                        e.getActor() == null ? "System" : e.getActor().getFullName(), e.getActorRole(),
                        e.getTags(), e.getNote()))
                .toList();
        return new DispatchOrderView(o.getReference(), o.getStatus(), o.getStatus().label(),
                o.getStatus().custodian(), o.getProvider().getId(), o.getProvider().getName(),
                o.getSlot().getStartsAt(), o.getSlot().getEndsAt(), o.getBagCount(), o.getTotal(),
                o.getAddressLine(), o.getDistrict(), support.tags(o), trip, o.getHoldReason(),
                o.isCodeLocked(), history);
    }

    public DriverJobView driver(Trip t) {
        Order o = t.getOrder();
        return new DriverJobView(t.getId(), t.getLeg(), t.getStatus(), o.getReference(), o.getStatus(),
                o.getAddressLine(), o.getDistrict(), o.getNotes(), o.getBagCount(), o.getProvider().getName(),
                o.getProvider().getLocation(), o.getSlot().getStartsAt(), o.getSlot().getEndsAt(),
                o.getTotal().toPlainString(), o.getHoldReason(), o.isCodeLocked());
    }
}
