package com.ghaslago;

import com.ghaslago.config.AppProperties;
import com.ghaslago.domain.*;
import com.ghaslago.security.LoginThrottle;
import com.ghaslago.security.TotpService;
import com.ghaslago.security.crypto.FieldEncryptor;
import com.ghaslago.service.handoff.*;
import com.ghaslago.service.validation.AddressPolicy;
import com.ghaslago.web.ApiException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unit tests: each rule on its own, without Spring or a database. */
class UnitTests {

    private static final String KEY = "Z2hhc2xhLWdvLWRlbW8ta2V5LTMyLWJ5dGVzISEhISE=";

    private static AppProperties props() {
        return new AppProperties(KEY, null, "Jeddah", List.of("Al Rawdah", "Al Safa"), 5, 90, null, null);
    }

    @Nested
    class BagTags {
        @Test
        void acceptsExactMatchInAnyOrder() {
            TagMatcher.requireExactMatch(List.of("BAG-1", "BAG-2"), TagMatcher.normalize(List.of(" bag-2 ", "bag-1")));
        }

        @Test
        void blocksWrongOrMissingTag() {
            assertThatThrownBy(() -> TagMatcher.requireExactMatch(List.of("BAG-1", "BAG-2"), List.of("BAG-1", "BAG-9")))
                    .isInstanceOf(ApiException.class).hasMessageContaining("BAG-9");
            assertThat(TagMatcher.compare(List.of("BAG-1", "BAG-2"), List.of("BAG-1")).missing()).isEqualTo(1);
        }

        @Test
        void rejectsDuplicateAndMalformedTags() {
            assertThatThrownBy(() -> TagMatcher.normalize(List.of("BAG-1", "bag-1"))).hasMessageContaining("twice");
            assertThatThrownBy(() -> TagMatcher.normalize(List.of("'; DROP TABLE bags; --")))
                    .isInstanceOf(ApiException.class);
        }
    }

    @Nested
    class ReturnCode {
        private Order order() {
            Order order = new Order("GG-AAAAAA", null, null, null, "Building 1, Test St", "Al Safa", null, 2,
                    BigDecimal.TEN, "request-1");
            order.setReturnCode("123456");
            return order;
        }

        @Test
        void acceptsTheRightCode() {
            ReturnCodeVerifier.requireValidCode(order(), "123456", 5);
        }

        @Test
        void locksAfterFiveWrongCodesAndThenRejectsEvenTheRightOne() {
            Order order = order();
            for (int i = 0; i < 4; i++) {
                assertThatThrownBy(() -> ReturnCodeVerifier.requireValidCode(order, "000000", 5))
                        .hasMessageContaining("Attempts left");
            }
            assertThatThrownBy(() -> ReturnCodeVerifier.requireValidCode(order, "000000", 5)).hasMessageContaining("locked");
            assertThat(order.isCodeLocked()).isTrue();
            assertThatThrownBy(() -> ReturnCodeVerifier.requireValidCode(order, "123456", 5)).hasMessageContaining("locked");
        }

        @Test
        void cashMustBeConfirmed() {
            assertThatThrownBy(() -> CashConfirmation.requireConfirmed(false)).isInstanceOf(ApiException.class);
        }
    }

    @Nested
    class States {
        @Test
        void allowsOnlyTheDocumentedTransitions() {
            assertThat(OrderStatus.BOOKED.canMoveTo(OrderStatus.COLLECTED)).isTrue();
            assertThat(OrderStatus.BOOKED.canMoveTo(OrderStatus.DELIVERED)).isFalse();
            assertThat(OrderStatus.COLLECTED.canMoveTo(OrderStatus.CANCELLED)).isFalse();
            assertThat(OrderStatus.OUT_FOR_RETURN.canMoveTo(OrderStatus.READY_FOR_RETURN)).isTrue();
            assertThat(OrderStatus.DELIVERED.isClosed()).isTrue();
        }
    }

    @Nested
    class AddressValidation {
        private final AddressPolicy policy = new AddressPolicy(props());

        @Test
        void acceptsPilotDistrict() {
            assertThat(policy.requireInPilotZone("jeddah", "al safa", "Umm Al Qura St")).isEqualTo("Al Safa");
        }

        @Test
        void rejectsRiyadhAndUnknownDistrict() {
            assertThatThrownBy(() -> policy.requireInPilotZone("Riyadh", "Al Safa", "King Rd")).hasMessageContaining("pilot");
            assertThatThrownBy(() -> policy.requireInPilotZone("Jeddah", "Obhur", "King Rd")).hasMessageContaining("outside");
        }
    }

    @Nested
    class Security {
        @Test
        void totpMatchesRfc6238TestVector() {
            // RFC 6238 appendix B: secret "12345678901234567890" at T=59 gives 94287082 (last 6 digits).
            String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
            TotpService totp = new TotpService();
            assertThat(totp.codeAt(secret, Instant.ofEpochSecond(59))).isEqualTo("287082");
            assertThat(totp.verify(secret, "287082", Instant.ofEpochSecond(61))).isTrue();
            assertThat(totp.verify(secret, "287082", Instant.ofEpochSecond(200))).isFalse();
        }

        @Test
        void encryptionRoundTripHidesTheValueAndDetectsTampering() {
            FieldEncryptor encryptor = new FieldEncryptor(props());
            String stored = encryptor.encrypt("Building 12, Test St");
            assertThat(stored).doesNotContain("Test");
            assertThat(encryptor.encrypt("Building 12, Test St")).isNotEqualTo(stored);
            assertThat(encryptor.decrypt(stored)).isEqualTo("Building 12, Test St");
            char last = stored.charAt(stored.length() - 3);
            String tampered = stored.substring(0, stored.length() - 3) + (last == 'A' ? 'B' : 'A')
                    + stored.substring(stored.length() - 2);
            assertThatThrownBy(() -> encryptor.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
        }

        @Test
        void repeatedFailuresAreThrottled() {
            LoginThrottle throttle = new LoginThrottle(Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
            for (int i = 0; i < 5; i++) throttle.failed("driver1@ghaslago.test", "10.0.0.1");
            assertThatThrownBy(() -> throttle.check("driver1@ghaslago.test", "10.0.0.2"))
                    .hasMessageContaining("Too many");
        }
    }
}
