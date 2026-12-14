package com.ghaslago.service;

import com.ghaslago.domain.*;
import com.ghaslago.repository.*;
import com.ghaslago.security.AuthUser;
import com.ghaslago.web.ApiException;
import org.springframework.stereotype.Component;

import java.util.List;

/** Small lookups shared by the role services. */
@Component
public class OrderSupport {

    private static final String REFERENCE_PATTERN = "GG-[A-Z0-9]{6}";

    private final OrderRepository orders;
    private final UserRepository users;
    private final BagRepository bags;
    private final TripRepository trips;

    public OrderSupport(OrderRepository orders, UserRepository users, BagRepository bags, TripRepository trips) {
        this.orders = orders;
        this.users = users;
        this.bags = bags;
        this.trips = trips;
    }

    public User user(AuthUser auth) {
        return users.findById(auth.id()).orElseThrow(ApiException::forbidden);
    }

    public Order order(String reference) {
        requireReference(reference);
        return orders.findByReference(reference).orElseThrow(() -> ApiException.notFound("Order"));
    }

    public Order lockOrder(String reference) {
        requireReference(reference);
        return orders.findByReferenceForUpdate(reference).orElseThrow(() -> ApiException.notFound("Order"));
    }

    private void requireReference(String reference) {
        if (reference == null || !reference.matches(REFERENCE_PATTERN)) {
            throw ApiException.badRequest("BAD_REFERENCE", "Invalid order reference.");
        }
    }

    public List<String> tags(Order order) {
        return bags.findByOrderIdOrderByTag(order.getId()).stream().map(Bag::getTag).toList();
    }

    public Trip openTrip(Order order) {
        return trips.findFirstByOrderIdAndStatusIn(order.getId(), TripStatus.OPEN).orElse(null);
    }

    public static void requireStatus(Order order, OrderStatus required) {
        if (order.getStatus() != required) {
            throw ApiException.conflict("STALE_TRANSITION",
                    "The order is now '" + order.getStatus().label() + "'. Refresh and try again.");
        }
    }

    public static void requireNoHold(Order order) {
        if (order.getHoldReason() != null) {
            throw ApiException.conflict("ON_HOLD", "Handoffs are blocked until dispatch resolves the reported issue.");
        }
    }
}
