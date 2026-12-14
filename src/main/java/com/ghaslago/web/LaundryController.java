package com.ghaslago.web;

import com.ghaslago.security.AuthUser;
import com.ghaslago.service.*;
import com.ghaslago.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Listing, intake and readiness. Role: LAUNDRY_STAFF. */
@RestController
@RequestMapping("/api/laundry")
public class LaundryController {

    private final LaundryService laundry;
    private final ProviderService providers;

    public LaundryController(LaundryService laundry, ProviderService providers) {
        this.laundry = laundry;
        this.providers = providers;
    }

    @GetMapping("/listing")
    public ProviderView listing(@AuthenticationPrincipal AuthUser user) {
        return providers.myListing(user);
    }

    @PutMapping("/listing")
    public ProviderView updateListing(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ListingRequest request) {
        return providers.updateListing(user, request);
    }

    @GetMapping("/orders")
    public List<LaundryOrderView> orders(@AuthenticationPrincipal AuthUser user) {
        return laundry.orders(user);
    }

    @PostMapping("/orders/{reference}/intake")
    public HandoffResult intake(@AuthenticationPrincipal AuthUser user, @PathVariable String reference, @Valid @RequestBody TagsRequest request) {
        return laundry.intake(user, reference, request);
    }

    @PostMapping("/orders/{reference}/ready")
    public HandoffResult ready(@AuthenticationPrincipal AuthUser user, @PathVariable String reference, @Valid @RequestBody ReadyRequest request) {
        return laundry.ready(user, reference, request);
    }

    @PostMapping("/orders/{reference}/check-in")
    public HandoffResult checkIn(@AuthenticationPrincipal AuthUser user, @PathVariable String reference, @Valid @RequestBody TagsRequest request) {
        return laundry.checkIn(user, reference, request);
    }

    @PostMapping("/orders/{reference}/mismatch")
    public HandoffResult mismatch(@AuthenticationPrincipal AuthUser user, @PathVariable String reference, @Valid @RequestBody ReportRequest request) {
        return laundry.reportMismatch(user, reference, request);
    }
}
