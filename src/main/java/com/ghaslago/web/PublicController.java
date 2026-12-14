package com.ghaslago.web;

import com.ghaslago.config.AppProperties;
import com.ghaslago.service.NearbyService;
import com.ghaslago.service.ProviderService;
import jakarta.validation.Valid;
import com.ghaslago.web.Dtos.*;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Public browsing: compare laundries and their pickup windows. */
@RestController
@RequestMapping("/api")
public class PublicController {

    public record Meta(String city, List<String> districts, boolean demo, String partnerEmail) {
    }

    private final ProviderService providers;
    private final NearbyService nearby;
    private final AppProperties props;

    public PublicController(ProviderService providers, NearbyService nearby, AppProperties props) {
        this.providers = providers;
        this.nearby = nearby;
        this.props = props;
    }

    @GetMapping("/meta")
    public Meta meta() {
        return new Meta(props.pilotCity(), props.pilotDistricts(), props.demo().showTotp(),
                props.partnerEmail());
    }

    @GetMapping("/providers")
    public List<ProviderView> providers() {
        return providers.list();
    }

    /** POST, so that the customer's position does not appear in URLs or access logs. */
    @PostMapping("/providers/nearby")
    public NearbyResult nearby(@Valid @RequestBody NearbyRequest request) {
        return nearby.rank(request);
    }

    @GetMapping("/providers/{id}/slots")
    public List<SlotView> slots(@PathVariable Long id) {
        return providers.slots(id);
    }
}
