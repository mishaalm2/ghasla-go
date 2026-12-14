package com.ghaslago.domain;

/** User roles from SRS section 2. Staff roles require a second factor (Assignment 3, A2). */
public enum Role {
    CUSTOMER,
    DRIVER,
    LAUNDRY_STAFF,
    DISPATCHER;

    public boolean requiresSecondFactor() {
        return this != CUSTOMER;
    }
}
