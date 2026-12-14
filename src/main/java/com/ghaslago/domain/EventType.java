package com.ghaslago.domain;

/** Every timeline and custody event recorded against an order (FR-09, FR-11). */
public enum EventType {
    BOOKED("Order booked", true),
    PICKUP_ASSIGNED("Pickup driver assigned", true),
    PICKUP_REASSIGNED("Pickup driver changed", true),
    COLLECTED("Bags collected from your door", true),
    PICKUP_FAILED("Pickup attempt missed", true),
    INTAKE_CONFIRMED("Bags received at the laundry", true),
    READY_FOR_RETURN("Clean, folded and packed", true),
    RETURN_ASSIGNED("Return driver assigned", true),
    RETURN_REASSIGNED("Return driver changed", true),
    OUT_FOR_RETURN("On the way back to you", true),
    RETURN_FAILED("Return attempt missed", true),
    RETURNED_TO_LAUNDRY("Bags checked back in at the laundry", true),
    DELIVERED("Delivered and paid", true),
    CANCELLED("Order cancelled", true),
    RESCHEDULED("Pickup rescheduled", true),
    MISMATCH_REPORTED("Handoff issue reported", false),
    INCIDENT_RESOLVED("Handoff issue resolved by dispatch", false),
    CODE_LOCKED("Return code locked after failed attempts", false),
    CODE_RESET("Return code attempts reset by dispatch", false);

    private final String label;
    private final boolean customerVisible;

    EventType(String label, boolean customerVisible) {
        this.label = label;
        this.customerVisible = customerVisible;
    }

    public String label() {
        return label;
    }

    public boolean customerVisible() {
        return customerVisible;
    }
}
