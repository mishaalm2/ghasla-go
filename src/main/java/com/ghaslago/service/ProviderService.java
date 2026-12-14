package com.ghaslago.service;

import com.ghaslago.domain.*;
import com.ghaslago.repository.*;
import com.ghaslago.security.AuthUser;
import com.ghaslago.web.ApiException;
import com.ghaslago.web.Dtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** Provider comparison and listing management (FR-02). */
@Service
public class ProviderService {

    private final ProviderRepository providers;
    private final PickupSlotRepository slots;
    private final OrderSupport support;
    private final Clock clock;

    public ProviderService(ProviderRepository providers, PickupSlotRepository slots, OrderSupport support, Clock clock) {
        this.providers = providers;
        this.slots = slots;
        this.support = support;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ProviderView> list() {
        return providers.findByActiveTrueOrderByTypeAscNameAsc().stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<SlotView> slots(Long providerId) {
        return slots.findByProviderIdAndStartsAtAfterOrderByStartsAt(providerId, LocalDateTime.now(clock)).stream()
                .filter(s -> s.remaining() > 0)
                .map(s -> new SlotView(s.getId(), s.getStartsAt(), s.getEndsAt(), s.remaining()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProviderView myListing(AuthUser auth) {
        return view(ownProvider(auth));
    }

    /** Staff can edit only their own listing: the provider comes from the account, not the request. */
    @Transactional
    public ProviderView updateListing(AuthUser auth, ListingRequest r) {
        Provider p = ownProvider(auth);
        p.setService(r.service().trim());
        p.setDescription(r.description() == null ? "" : r.description().trim());
        p.setBagLimit(r.bagLimit());
        p.setPricePerBag(r.pricePerBag());
        p.setTurnaroundHours(r.turnaroundHours());
        p.touch();
        return view(p);
    }

    private Provider ownProvider(AuthUser auth) {
        Provider p = support.user(auth).getProvider();
        if (p == null) throw ApiException.forbidden();
        return p;
    }

    private ProviderView view(Provider p) {
        List<SlotView> open = slots(p.getId());
        return new ProviderView(p.getId(), p.getName(), p.getType(), p.getService(), p.getDescription(),
                p.getBagLimit(), p.getPricePerBag(), p.getTurnaroundHours(), p.getLocation(),
                p.getLatitude(), p.getLongitude(),
                open.isEmpty() ? null : open.get(0).startsAt(), open.size());
    }
}
