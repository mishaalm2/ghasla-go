package com.ghaslago.web;

import com.ghaslago.security.AuthUser;
import com.ghaslago.service.*;
import com.ghaslago.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Assigned jobs and handoffs. Role: DRIVER. */
@RestController
@RequestMapping("/api/driver")
public class DriverController {

    private final DriverService driver;

    public DriverController(DriverService driver) {
        this.driver = driver;
    }

    @GetMapping("/jobs")
    public List<DriverJobView> jobs(@AuthenticationPrincipal AuthUser user) {
        return driver.jobs(user);
    }

    @PostMapping("/trips/{tripId}/check-tags")
    public TagCheck checkTags(@AuthenticationPrincipal AuthUser user, @PathVariable Long tripId, @Valid @RequestBody CheckTagsRequest request) {
        return driver.checkTags(user, tripId, request);
    }

    @PostMapping("/trips/{tripId}/collect")
    public HandoffResult collect(@AuthenticationPrincipal AuthUser user, @PathVariable Long tripId, @Valid @RequestBody TagsRequest request) {
        return driver.collect(user, tripId, request);
    }

    @PostMapping("/trips/{tripId}/deliver")
    public HandoffResult deliver(@AuthenticationPrincipal AuthUser user, @PathVariable Long tripId, @Valid @RequestBody DeliverRequest request) {
        return driver.deliver(user, tripId, request);
    }

    @PostMapping("/trips/{tripId}/fail")
    public HandoffResult fail(@AuthenticationPrincipal AuthUser user, @PathVariable Long tripId, @Valid @RequestBody ReportRequest request) {
        return driver.fail(user, tripId, request);
    }

    @PostMapping("/trips/{tripId}/mismatch")
    public HandoffResult mismatch(@AuthenticationPrincipal AuthUser user, @PathVariable Long tripId, @Valid @RequestBody ReportRequest request) {
        return driver.reportMismatch(user, tripId, request);
    }
}
