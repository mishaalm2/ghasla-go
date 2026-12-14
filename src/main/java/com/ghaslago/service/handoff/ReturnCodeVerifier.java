package com.ghaslago.service.handoff;

import com.ghaslago.domain.Order;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Check 2 of a handoff: the customer's six digit code, limited to N failed attempts (NFR-02). */
public final class ReturnCodeVerifier {

    private ReturnCodeVerifier() {
    }

    public static void requireValidCode(Order order, String entered, int maxAttempts) {
        if (order.isCodeLocked()) {
            throw locked();
        }
        boolean matches = order.getReturnCode() != null && MessageDigest.isEqual(
                order.getReturnCode().getBytes(StandardCharsets.US_ASCII),
                entered.getBytes(StandardCharsets.US_ASCII));
        if (matches) {
            return;
        }
        order.setCodeFailedAttempts(order.getCodeFailedAttempts() + 1);
        if (order.getCodeFailedAttempts() >= maxAttempts) {
            order.setCodeLocked(true);
            throw locked();
        }
        int left = maxAttempts - order.getCodeFailedAttempts();
        throw new InvalidReturnCodeException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_CODE",
                "Wrong return code. The order stays open. Attempts left: " + left + ".");
    }

    private static InvalidReturnCodeException locked() {
        return new InvalidReturnCodeException(HttpStatus.LOCKED, "CODE_LOCKED",
                "Return code is locked after too many attempts. Ask dispatch to reset it.");
    }
}
