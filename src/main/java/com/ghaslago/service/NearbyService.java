package com.ghaslago.service;

import com.ghaslago.web.ApiException;
import com.ghaslago.web.Dtos.*;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Distance and recommendation. The score is deliberately simple so it can be explained:
 * closeness 50%, price 20%, turnaround 15%, earliest pickup 15%.
 * The customer's position is used for one calculation only; it is never stored or logged.
 */
@Service
public class NearbyService {

    static final double NEAR_KM = 6;
    static final double SERVICE_RADIUS_KM = 25;

    /** Approximate district centres, used when the browser does not share a position. */
    private static final Map<String, double[]> DISTRICTS = Map.of(
            "Al Rawdah", new double[]{21.5700, 39.1560},
            "Al Safa", new double[]{21.5810, 39.2090},
            "Al Zahra", new double[]{21.5900, 39.1350},
            "Al Salamah", new double[]{21.5930, 39.1520},
            "Al Nahdah", new double[]{21.6200, 39.1300});

    private final ProviderService providers;
    private final Clock clock;

    public NearbyService(ProviderService providers, Clock clock) {
        this.providers = providers;
        this.clock = clock;
    }

    public NearbyResult rank(NearbyRequest r) {
        double[] origin;
        if (r.latitude() != null && r.longitude() != null) {
            origin = new double[]{r.latitude(), r.longitude()};
        } else if (r.district() != null && DISTRICTS.containsKey(r.district())) {
            origin = DISTRICTS.get(r.district());
        } else {
            throw ApiException.badRequest("LOCATION_REQUIRED", "Share your location or choose a district.");
        }
        return rank(providers.list(), origin[0], origin[1], LocalDateTime.now(clock));
    }

    static NearbyResult rank(List<ProviderView> list, double lat, double lng, LocalDateTime now) {
        Map<Long, Double> km = new HashMap<>();
        for (ProviderView p : list) {
            km.put(p.id(), distanceKm(lat, lng, p.latitude().doubleValue(), p.longitude().doubleValue()));
        }
        boolean outside = km.values().stream().allMatch(d -> d > SERVICE_RADIUS_KM);

        List<ProviderView> open = list.stream().filter(p -> p.nextSlot() != null).toList();
        double nearest = open.stream().mapToDouble(p -> km.get(p.id())).min().orElse(0);
        double cheapest = open.stream().mapToDouble(p -> p.pricePerBag().doubleValue()).min().orElse(0);
        int fastest = open.stream().mapToInt(ProviderView::turnaroundHours).min().orElse(0);
        LocalDateTime earliest = open.stream().map(ProviderView::nextSlot).min(LocalDateTime::compareTo).orElse(now);

        Map<Long, Double> score = new HashMap<>();
        for (ProviderView p : open) {
            score.put(p.id(), 0.50 / (1 + km.get(p.id()) / 3)
                    + 0.20 * cheapest / p.pricePerBag().doubleValue()
                    + 0.15 * fastest / p.turnaroundHours()
                    + 0.15 * (wait(now, earliest) / wait(now, p.nextSlot())));
        }
        Long best = outside ? null : score.entrySet().stream()
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);

        Comparator<ProviderView> order = outside
                ? Comparator.comparingDouble(p -> km.get(p.id()))
                : Comparator.comparingDouble(p -> -score.getOrDefault(p.id(), 0.0));
        return new NearbyResult(outside, list.stream().sorted(order).map(p -> {
            double d = km.get(p.id());
            List<String> reasons = new ArrayList<>();
            if (p.nextSlot() != null) {
                if (d == nearest) reasons.add("NEAREST");
                if (p.pricePerBag().doubleValue() == cheapest) reasons.add("CHEAPEST");
                if (p.turnaroundHours() == fastest) reasons.add("FASTEST");
                if (p.nextSlot().equals(earliest)) reasons.add("EARLIEST");
            }
            return new NearbyProvider(p.id(), Math.round(d * 10) / 10.0, d <= NEAR_KM,
                    p.id().equals(best), reasons);
        }).toList());
    }

    /** Minutes until the slot, plus one hour so that very close slots do not dominate. */
    private static double wait(LocalDateTime now, LocalDateTime slot) {
        return Duration.between(now, slot).toMinutes() + 60.0;
    }

    /** Great circle (haversine) distance. */
    static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLng / 2), 2);
        return 6371 * 2 * Math.asin(Math.sqrt(a));
    }
}
