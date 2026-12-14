package com.ghaslago.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Order states and custody rules (SRS "Order states and custody").
 * The transition table is the single source of truth: any change that is not listed
 * here is a stale transition and the API answers 409.
 */
public enum OrderStatus {
    BOOKED("Booked", "Customer"),
    COLLECTED("Collected", "Pickup driver"),
    AT_LAUNDRY("At laundry", "Laundry"),
    READY_FOR_RETURN("Ready for return", "Laundry"),
    OUT_FOR_RETURN("Out for return", "Return driver"),
    DELIVERED("Delivered", "Customer"),
    CANCELLED("Cancelled", "Customer");

    private final String label;
    private final String custodian;

    OrderStatus(String label, String custodian) {
        this.label = label;
        this.custodian = custodian;
    }

    public String label() {
        return label;
    }

    public String custodian() {
        return custodian;
    }

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = Map.of(
            BOOKED, EnumSet.of(COLLECTED, CANCELLED),
            COLLECTED, EnumSet.of(AT_LAUNDRY),
            AT_LAUNDRY, EnumSet.of(READY_FOR_RETURN),
            READY_FOR_RETURN, EnumSet.of(OUT_FOR_RETURN),
            // a failed return keeps OUT_FOR_RETURN until the laundry scans the bags back in
            OUT_FOR_RETURN, EnumSet.of(DELIVERED, READY_FOR_RETURN),
            DELIVERED, EnumSet.noneOf(OrderStatus.class),
            CANCELLED, EnumSet.noneOf(OrderStatus.class));

    public boolean canMoveTo(OrderStatus next) {
        return ALLOWED.get(this).contains(next);
    }

    public boolean isClosed() {
        return this == DELIVERED || this == CANCELLED;
    }
}
