package com.ghaslago.service;

import com.ghaslago.domain.ProviderType;
import com.ghaslago.web.Dtos.NearbyResult;
import com.ghaslago.web.Dtos.ProviderView;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class NearbyServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 8, 0);

    private static ProviderView provider(long id, double lat, String price) {
        return new ProviderView(id, "P" + id, ProviderType.PARTNER, "Wash", "", 5, new BigDecimal(price), 48, "x",
                BigDecimal.valueOf(lat), BigDecimal.valueOf(39.15), NOW.plusHours(3), 1);
    }

    @Test
    void distanceOfOneDegreeOfLatitudeIsAbout111Km() {
        assertThat(NearbyService.distanceKm(21, 39, 22, 39)).isCloseTo(111.2, within(0.5));
    }

    @Test
    void recommendsTheClearlyCloserLaundryEvenIfSlightlyDearer() {
        NearbyResult result = NearbyService.rank(
                List.of(provider(1, 21.70, "30.00"), provider(2, 21.571, "35.00")), 21.57, 39.15, NOW);
        assertThat(result.outsideArea()).isFalse();
        assertThat(result.providers().get(0).id()).isEqualTo(2);
        assertThat(result.providers().get(0).recommended()).isTrue();
        assertThat(result.providers().get(0).near()).isTrue();
        assertThat(result.providers().get(1).reasons()).contains("CHEAPEST").doesNotContain("NEAREST");
    }

    @Test
    void outsideTheServiceAreaNothingIsRecommendedAndOrderIsByDistance() {
        // Makkah is roughly 70 km from the pilot zone
        NearbyResult result = NearbyService.rank(
                List.of(provider(1, 21.70, "30.00"), provider(2, 21.57, "35.00")), 21.42, 39.83, NOW);
        assertThat(result.outsideArea()).isTrue();
        assertThat(result.providers()).noneMatch(p -> p.recommended() || p.near());
        assertThat(result.providers().get(0).distanceKm()).isLessThan(result.providers().get(1).distanceKm());
    }
}
