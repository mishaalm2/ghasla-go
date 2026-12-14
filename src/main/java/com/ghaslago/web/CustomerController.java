package com.ghaslago.web;

import com.ghaslago.security.AuthUser;
import com.ghaslago.service.*;
import com.ghaslago.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Customer booking, tracking and account. Role: CUSTOMER. */
@RestController
@RequestMapping("/api/customer")
public class CustomerController {

    private final BookingService booking;
    private final AuthService auth;
    private final PrivacyService privacy;

    public CustomerController(BookingService booking, AuthService auth, PrivacyService privacy) {
        this.booking = booking;
        this.auth = auth;
        this.privacy = privacy;
    }

    @GetMapping("/orders")
    public List<CustomerOrderView> orders(@AuthenticationPrincipal AuthUser user) {
        return booking.myOrders(user);
    }

    @PostMapping("/orders")
    public CustomerOrderView book(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody BookingRequest request) {
        return booking.book(user, request);
    }

    @GetMapping("/orders/{reference}")
    public CustomerOrderView order(@AuthenticationPrincipal AuthUser user, @PathVariable String reference) {
        return booking.myOrder(user, reference);
    }

    @PostMapping("/orders/{reference}/cancel")
    public CustomerOrderView cancel(@AuthenticationPrincipal AuthUser user, @PathVariable String reference) {
        return booking.cancel(user, reference);
    }

    @PutMapping("/profile")
    public UserView profile(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ProfileRequest request) {
        return auth.updateProfile(user, request);
    }

    @PostMapping("/deletion-request")
    public void requestDeletion(@AuthenticationPrincipal AuthUser user) {
        privacy.requestDeletion(user);
    }
}
