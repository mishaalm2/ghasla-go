package com.ghaslago.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Status of one driver trip (pickup leg or return leg).
 * ASSIGNED: driver assigned, no custody yet (reassignment allowed).
 * IN_CUSTODY: driver has scanned and accepted the bags.
 * RETURNING_TO_LAUNDRY: return attempt failed, driver keeps custody until laundry check-in.
 */
public enum TripStatus {
    ASSIGNED,
    IN_CUSTODY,
    RETURNING_TO_LAUNDRY,
    COMPLETED,
    FAILED,
    CANCELLED;

    public static final Set<TripStatus> OPEN = EnumSet.of(ASSIGNED, IN_CUSTODY, RETURNING_TO_LAUNDRY);

    public boolean isOpen() {
        return OPEN.contains(this);
    }
}
