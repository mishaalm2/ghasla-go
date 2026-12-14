package com.ghaslago.web;

import com.ghaslago.security.AuthUser;
import com.ghaslago.service.*;
import com.ghaslago.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Assignment and exceptions. Role: DISPATCHER. */
@RestController
@RequestMapping("/api/dispatch")
public class DispatchController {

    private final DispatchService dispatch;

    public DispatchController(DispatchService dispatch) {
        this.dispatch = dispatch;
    }

    @GetMapping("/orders")
    public List<DispatchOrderView> orders() {
        return dispatch.activeOrders();
    }

    @GetMapping("/drivers")
    public List<DriverView> drivers() {
        return dispatch.drivers();
    }

    @PostMapping("/orders/{reference}/assign")
    public DispatchOrderView assign(@AuthenticationPrincipal AuthUser user, @PathVariable String reference, @Valid @RequestBody AssignRequest request) {
        return dispatch.assign(user, reference, request);
    }

    @PostMapping("/orders/{reference}/reschedule")
    public DispatchOrderView reschedule(@AuthenticationPrincipal AuthUser user, @PathVariable String reference, @Valid @RequestBody RescheduleRequest request) {
        return dispatch.reschedule(user, reference, request);
    }

    @PostMapping("/orders/{reference}/cancel")
    public DispatchOrderView cancel(@AuthenticationPrincipal AuthUser user, @PathVariable String reference) {
        return dispatch.cancel(user, reference);
    }

    @PostMapping("/orders/{reference}/reset-code")
    public DispatchOrderView resetCode(@AuthenticationPrincipal AuthUser user, @PathVariable String reference) {
        return dispatch.resetCode(user, reference);
    }

    @PostMapping("/orders/{reference}/resolve-incident")
    public DispatchOrderView resolve(@AuthenticationPrincipal AuthUser user, @PathVariable String reference) {
        return dispatch.resolveIncident(user, reference);
    }
}
