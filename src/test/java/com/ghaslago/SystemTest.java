package com.ghaslago;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ghaslago.repository.UserRepository;
import com.ghaslago.security.TotpService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Automated system test: the real server on a real port, a real relational database and HTTP
 * calls exactly as the web pages make them.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SystemTest {

    private static final String PASSWORD = "GhaslaDemo#2026";

    @LocalServerPort
    int port;
    @Autowired
    UserRepository users;
    @Autowired
    TotpService totp;
    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper json = new ObjectMapper();

    private record Reply(int status, JsonNode body) {
    }

    // ---------- the main workflow ----------

    @Test
    void fullRoundTripWithFailedReturnWrongCodeAndRetries() {
        String faisal = signIn("faisal");
        String dispatcher = signIn("dispatch");
        String driver = signIn("driver1");
        String laundry = signIn("rawdah");

        JsonNode order = book(faisal, "Al Rawdah Clean", 2, UUID.randomUUID().toString()).body();
        String ref = order.get("reference").asText();
        assertThat(order.get("status").asText()).isEqualTo("BOOKED");
        assertThat(order.get("total").asDouble()).isEqualTo(70.0);

        // Pickup
        assign(dispatcher, ref, "driver1");
        JsonNode job = jobFor(driver, ref);
        long pickup = job.get("tripId").asLong();
        List<String> tags = List.of("SYS-0001", "SYS-0002");
        String eventId = UUID.randomUUID().toString();
        Map<String, Object> collect = Map.of("eventId", eventId, "tags", tags);
        assertThat(post(driver, "/driver/trips/" + pickup + "/collect", collect).body().get("status").asText())
                .isEqualTo("COLLECTED");
        // NFR-04: the retry after a dropped connection creates no second event
        Reply retry = post(driver, "/driver/trips/" + pickup + "/collect", collect);
        assertThat(retry.body().get("duplicate").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from order_events where event_id = ?", Integer.class, eventId))
                .isEqualTo(1);
        // A customer cannot cancel after collection
        assertThat(post(faisal, "/customer/orders/" + ref + "/cancel", null).status()).isEqualTo(409);

        // Intake: a wrong tag blocks the handoff
        Reply wrong = post(laundry, "/laundry/orders/" + ref + "/intake", event("tags", List.of("SYS-0001", "SYS-9999")));
        assertThat(wrong.status()).isEqualTo(409);
        assertThat(wrong.body().get("code").asText()).isEqualTo("TAG_MISMATCH");
        ok(post(laundry, "/laundry/orders/" + ref + "/intake", event("tags", tags)));
        assertThat(get(driver, "/driver/jobs").body()).isEmpty();
        ok(post(laundry, "/laundry/orders/" + ref + "/ready",
                event("washed", true, "dried", true, "folded", true, "packed", true)));

        // Only the customer sees the return code
        String code = get(faisal, "/customer/orders/" + ref).body().get("returnCode").asText();
        assertThat(code).matches("\\d{6}");
        assertThat(get(dispatcher, "/dispatch/orders").body().toString()).doesNotContain(code);
        assertThat(get(laundry, "/laundry/orders").body().toString()).doesNotContain(code).doesNotContain("Building");

        // Return attempt fails, bags go back to the laundry
        assign(dispatcher, ref, "driver1");
        long first = jobFor(driver, ref).get("tripId").asLong();
        ok(post(driver, "/driver/trips/" + first + "/collect", event("tags", tags)));
        ok(post(driver, "/driver/trips/" + first + "/fail", event("reason", "Customer not at home")));
        assertThat(get(faisal, "/customer/orders/" + ref).body().get("status").asText()).isEqualTo("OUT_FOR_RETURN");
        ok(post(laundry, "/laundry/orders/" + ref + "/check-in", event("tags", tags)));

        // Second return: wrong code keeps the order open, the right code closes it once
        assign(dispatcher, ref, "driver1");
        long second = jobFor(driver, ref).get("tripId").asLong();
        ok(post(driver, "/driver/trips/" + second + "/collect", event("tags", tags)));
        String wrongCode = code.equals("000000") ? "000001" : "000000";
        Reply bad = post(driver, "/driver/trips/" + second + "/deliver",
                event("tags", tags, "code", wrongCode, "cashCollected", true));
        assertThat(bad.status()).isEqualTo(422);
        assertThat(jdbc.queryForObject("select code_failed_attempts from orders where reference = ?", Integer.class, ref))
                .isEqualTo(1);
        assertThat(post(driver, "/driver/trips/" + second + "/deliver",
                event("tags", tags, "code", "A12B34", "cashCollected", true)).status()).isEqualTo(400);
        Map<String, Object> deliver = event("tags", tags, "code", code, "cashCollected", true);
        assertThat(post(driver, "/driver/trips/" + second + "/deliver", deliver).body().get("status").asText())
                .isEqualTo("DELIVERED");
        assertThat(post(driver, "/driver/trips/" + second + "/deliver", deliver).body().get("duplicate").asBoolean())
                .isTrue();
        assertThat(get(driver, "/driver/jobs").body()).isEmpty();

        // Encrypted at rest (A4)
        assertThat(jdbc.queryForObject("select address_enc from orders where reference = ?", String.class, ref))
                .startsWith("v1:").doesNotContain("Building");
    }

    // ---------- access control, validation and concurrency ----------

    @Test
    void protectedRequestsAreRefused() {
        String faisal = signIn("faisal");
        String sara = signIn("sara");
        String ref = book(faisal, "Ghasla Go Laundry", 1, UUID.randomUUID().toString()).body().get("reference").asText();

        assertThat(get(null, "/customer/orders").status()).isEqualTo(401);
        assertThat(get("forged-token", "/customer/orders").status()).isEqualTo(401);
        assertThat(get(sara, "/customer/orders/" + ref).status()).isEqualTo(403);
        assertThat(get(faisal, "/dispatch/orders").status()).isEqualTo(403);
        // A partner shop cannot open an in-house order
        assertThat(post(signIn("rawdah"), "/laundry/orders/" + ref + "/intake", event("tags", List.of("XXXX-1"))).status())
                .isEqualTo(403);
        // A driver without the assignment cannot act on the trip
        assign(signIn("dispatch"), ref, "driver2");
        long trip = jobFor(signIn("driver2"), ref).get("tripId").asLong();
        assertThat(post(signIn("driver1"), "/driver/trips/" + trip + "/collect", event("tags", List.of("XXXX-1"))).status())
                .isEqualTo(403);
        // SQL text in a reference is rejected by format before any query
        assertThat(get(faisal, "/customer/orders/1'%20OR%20'1'='1").status()).isEqualTo(400);
        ok(post(faisal, "/customer/orders/" + ref + "/cancel", null));
    }

    @Test
    void nearbyLaundriesArePublicButNeedALocation() {
        assertThat(post(null, "/providers/nearby", Map.of("district", "Al Safa")).body().get("providers").size())
                .isEqualTo(3);
        assertThat(post(null, "/providers/nearby", Map.of()).body().get("code").asText())
                .isEqualTo("LOCATION_REQUIRED");
    }

    @Test
    void staffSignInNeedsTheSecondFactor() {
        Reply noCode = post(null, "/auth/login", Map.of("email", "driver2@ghaslago.test", "password", PASSWORD));
        assertThat(noCode.status()).isEqualTo(401);
        assertThat(noCode.body().get("code").asText()).isEqualTo("TOTP_REQUIRED");
    }

    @Test
    void invalidBookingsAreRejected() {
        String faisal = signIn("faisal");
        Map<String, Object> base = booking(faisal, "Al Safa Laundry", 1, UUID.randomUUID().toString());
        assertThat(post(faisal, "/customer/orders", with(base, "bagCount", 2.5)).status()).isEqualTo(400);
        assertThat(post(faisal, "/customer/orders", with(base, "bagCount", 0)).status()).isEqualTo(400);
        assertThat(post(faisal, "/customer/orders", with(base, "bagCount", 4)).body().get("code").asText())
                .isEqualTo("BAG_LIMIT");
        assertThat(post(faisal, "/customer/orders", with(base, "city", "Riyadh")).body().get("code").asText())
                .isEqualTo("OUTSIDE_ZONE");
        assertThat(post(faisal, "/customer/orders", with(base, "buildingNumber", "")).status()).isEqualTo(400);
    }

    @Test
    void repeatedRequestIdReturnsTheSameOrderAndCancelReleasesTheSlot() {
        String faisal = signIn("faisal");
        Map<String, Object> body = booking(faisal, "Al Safa Laundry", 1, UUID.randomUUID().toString());
        long slot = ((Number) body.get("slotId")).longValue();
        int before = booked(slot);
        String first = post(faisal, "/customer/orders", body).body().get("reference").asText();
        String second = post(faisal, "/customer/orders", body).body().get("reference").asText();
        assertThat(second).isEqualTo(first);
        assertThat(booked(slot)).isEqualTo(before + 1);
        ok(post(faisal, "/customer/orders/" + first + "/cancel", null));
        assertThat(booked(slot)).isEqualTo(before);
    }

    @Test
    void simultaneousBookingsNeverOverfillASlot() {
        String sara = signIn("sara");
        JsonNode provider = provider("Ghasla Go Laundry");
        JsonNode slots = get(null, "/providers/" + provider.get("id").asLong() + "/slots").body();
        long slot = slots.get(slots.size() - 1).get("id").asLong();   // capacity 4, unused by other tests
        List<CompletableFuture<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Map<String, Object> body = booking(sara, "Ghasla Go Laundry", 1, UUID.randomUUID().toString());
            calls.add(CompletableFuture.supplyAsync(() -> post(sara, "/customer/orders", with(body, "slotId", slot)).status()));
        }
        List<Integer> statuses = calls.stream().map(CompletableFuture::join).toList();
        assertThat(statuses).filteredOn(s -> s == 200).hasSize(4);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(8);
        assertThat(booked(slot)).isEqualTo(4);
    }

    // ---------- helpers ----------

    private int booked(long slot) {
        return jdbc.queryForObject("select booked from pickup_slots where id = ?", Integer.class, slot);
    }

    private String signIn(String name) {
        String email = name + "@ghaslago.test";
        String secret = users.findByEmailIgnoreCase(email).orElseThrow().getTotpSecret();
        String code = secret == null ? "" : totp.codeAt(secret, Instant.now());
        Reply reply = post(null, "/auth/login", Map.of("email", email, "password", PASSWORD, "totp", code));
        ok(reply);
        return reply.body().get("token").asText();
    }

    private JsonNode provider(String name) {
        for (JsonNode p : get(null, "/providers").body()) {
            if (p.get("name").asText().equals(name)) return p;
        }
        throw new AssertionError("No provider " + name);
    }

    private Map<String, Object> booking(String token, String providerName, int bags, String requestId) {
        long providerId = provider(providerName).get("id").asLong();
        long slot = get(token, "/providers/" + providerId + "/slots").body().get(0).get("id").asLong();
        return Map.of("requestId", requestId, "providerId", providerId, "slotId", slot, "bagCount", bags,
                "city", "Jeddah", "district", "Al Rawdah", "street", "Test Street", "buildingNumber", "12");
    }

    private Reply book(String token, String providerName, int bags, String requestId) {
        Reply reply = post(token, "/customer/orders", booking(token, providerName, bags, requestId));
        ok(reply);
        return reply;
    }

    private void assign(String dispatcher, String ref, String driver) {
        long id = users.findByEmailIgnoreCase(driver + "@ghaslago.test").orElseThrow().getId();
        ok(post(dispatcher, "/dispatch/orders/" + ref + "/assign", Map.of("driverId", id)));
    }

    private JsonNode jobFor(String driver, String ref) {
        for (JsonNode job : get(driver, "/driver/jobs").body()) {
            if (job.get("reference").asText().equals(ref)) return job;
        }
        throw new AssertionError("No job for " + ref);
    }

    private static Map<String, Object> event(Object... pairs) {
        Map<String, Object> map = new java.util.HashMap<>();
        map.put("eventId", UUID.randomUUID().toString());
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], pairs[i + 1]);
        return map;
    }

    private static Map<String, Object> with(Map<String, Object> base, String key, Object value) {
        Map<String, Object> copy = new java.util.HashMap<>(base);
        copy.put(key, value);
        return copy;
    }

    private static void ok(Reply reply) {
        assertThat(reply.status()).as(String.valueOf(reply.body())).isEqualTo(200);
    }

    private Reply get(String token, String path) {
        return send(token, path, HttpRequest.newBuilder().GET());
    }

    private Reply post(String token, String path, Object body) {
        try {
            var publisher = body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
            return send(token, path, HttpRequest.newBuilder().header("Content-Type", "application/json").POST(publisher));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private Reply send(String token, String path, HttpRequest.Builder request) {
        request.uri(URI.create("http://localhost:" + port + "/api" + path));
        if (token != null) request.header("Authorization", "Bearer " + token);
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            return new Reply(response.statusCode(),
                    response.body().isEmpty() ? json.nullNode() : json.readTree(response.body()));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
