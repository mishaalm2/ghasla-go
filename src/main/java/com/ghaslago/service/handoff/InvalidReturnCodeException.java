package com.ghaslago.service.handoff;

import com.ghaslago.web.ApiException;
import org.springframework.http.HttpStatus;

/**
 * A wrong return code. It is a separate type because the delivery transaction must still
 * commit the failed-attempt counter when this is thrown (noRollbackFor).
 */
public class InvalidReturnCodeException extends ApiException {

    public InvalidReturnCodeException(HttpStatus status, String code, String message) {
        super(status, code, message);
    }
}
