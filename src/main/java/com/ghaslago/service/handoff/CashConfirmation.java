package com.ghaslago.service.handoff;

import com.ghaslago.web.ApiException;

/** Check 3 of a handoff: the driver confirms the cash was collected (FR-08). */
public final class CashConfirmation {

    private CashConfirmation() {
    }

    public static void requireConfirmed(boolean cashCollected) {
        if (!cashCollected) {
            throw ApiException.badRequest("CASH_NOT_CONFIRMED", "Confirm that the cash was collected.");
        }
    }
}
