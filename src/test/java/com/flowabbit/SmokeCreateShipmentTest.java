package com.flowabbit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowabbit.http.HttpResponse;
import com.flowabbit.resources.tms.ShipmentsResource;
import com.flowabbit.runtime.errors.FlowabbitServerError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** End-to-end mock-HTTP smoke — OAuth → create_shipment. */
class SmokeCreateShipmentTest {

    @Test
    void oauthThenCreateShipment() throws Exception {
        FakeHttpClient http = new FakeHttpClient();
        FakeClock clock = new FakeClock();
        http.add("POST", "/oauth/token", 200, mapOf("access_token", "tk_test_abc",
                "token_type", "Bearer",
                "expires_in", 3600));

        Map<String, String> rlHeaders = new LinkedHashMap<>();
        rlHeaders.put("RateLimit-Limit", "100");
        rlHeaders.put("RateLimit-Remaining", "97");
        rlHeaders.put("RateLimit-Reset", "60");
        rlHeaders.put("RateLimit-Policy", "100;w=60");
        rlHeaders.put("X-Request-Id", "req_abc123");
        http.add("POST", "/tms/shipments", 200, mapOf("shipment_id", "shp_xyz", "status", "queued"), rlHeaders);

        FlowabbitClient client = FlowabbitClient.builder()
                .clientId("cid")
                .clientSecret("secret")
                .baseUrl("https://api.example.test")
                .httpClient(http)
                .clock(clock)
                .build();

        ApiResponse res = client.tms().shipments().create(shipments("REF-1"));

        assertEquals(200, res.getHttpStatus());
        Map<String, Object> data = (Map<String, Object>) res.getData();
        assertEquals("shp_xyz", data.get("shipment_id"));
        assertEquals("queued", data.get("status"));
        assertEquals("req_abc123", res.getRequestId());
        assertEquals(100, res.getRateLimit().getLimit());
        assertEquals(97, res.getRateLimit().getRemaining());
        assertEquals(60, res.getRateLimit().getReset());
        assertEquals("100;w=60", res.getRateLimit().getPolicy());

        List<FakeHttpClient.Call> tokenCalls = filter(http.calls, "/oauth/token");
        List<FakeHttpClient.Call> bizCalls = filter(http.calls, "/tms/shipments");
        assertEquals(1, tokenCalls.size(), "token endpoint fetched exactly once");
        assertEquals(1, bizCalls.size());
        // baseUrl is the domain; every request path carries the /api/v1 prefix.
        assertEquals("https://api.example.test/api/v1/oauth/token", tokenCalls.get(0).url);
        assertEquals("https://api.example.test/api/v1/tms/shipments", bizCalls.get(0).url);

        Map<String, String> h = bizCalls.get(0).headers;
        assertEquals("Bearer tk_test_abc", h.get("Authorization"));
        assertEquals("application/json", h.get("Content-Type"));
        assertFalse(h.containsKey("Idempotency-Key"), "Idempotency-Key header must not be sent");
        Map<?, ?> sent = new ObjectMapper().readValue(bizCalls.get(0).body, Map.class);
        assertFalse(sent.containsKey("customer_id"), "customer_id comes from the token");
        assertEquals(shipments("REF-1"), sent);
    }

    @Test
    void tokenCachedAcrossTwoCalls() {
        FakeHttpClient http = new FakeHttpClient();
        FakeClock clock = new FakeClock();
        http.add("POST", "/oauth/token", 200, mapOf("access_token", "tk_cached", "token_type", "Bearer", "expires_in", 3600));
        http.add("POST", "/tms/shipments", 200, mapOf("shipment_id", "shp_1", "status", "queued"));

        FlowabbitClient client = FlowabbitClient.builder()
                .clientId("cid").clientSecret("secret")
                .baseUrl("https://api.example.test")
                .httpClient(http).clock(clock).build();

        client.tms().shipments().create(shipments("REF-1"));
        client.tms().shipments().create(shipments("REF-2"));

        List<FakeHttpClient.Call> tokenCalls = filter(http.calls, "/oauth/token");
        List<FakeHttpClient.Call> bizCalls = filter(http.calls, "/tms/shipments");
        assertEquals(1, tokenCalls.size(), "token cached, second business call reuses it");
        assertEquals(2, bizCalls.size());
    }

    @Test
    void fiveXXRetriedWhenEveryEntryHasReferenceNo() {
        FakeHttpClient http = new FakeHttpClient();
        FakeClock clock = new FakeClock();
        http.add("POST", "/oauth/token", 200, mapOf("access_token", "tk", "token_type", "Bearer", "expires_in", 3600));
        Map<String, String> retryHdr = new LinkedHashMap<>();
        retryHdr.put("Retry-After", "0");
        http.addSequence("POST", "/tms/shipments", Arrays.asList(
                new HttpResponse(503, retryHdr, "{\"error_code\":\"upstream_unavailable\"}".getBytes(StandardCharsets.UTF_8)),
                new HttpResponse(503, retryHdr, "{\"error_code\":\"upstream_unavailable\"}".getBytes(StandardCharsets.UTF_8)),
                new HttpResponse(200, new LinkedHashMap<>(), "{\"shipment_id\":\"shp_retry_ok\",\"status\":\"queued\"}".getBytes(StandardCharsets.UTF_8))
        ));

        FlowabbitClient client = FlowabbitClient.builder()
                .clientId("cid").clientSecret("secret")
                .baseUrl("https://api.example.test")
                .httpClient(http).clock(clock).build();

        ApiResponse res = client.tms().shipments().create(shipments("REF-retry-1", "REF-retry-2"));
        List<FakeHttpClient.Call> bizCalls = filter(http.calls, "/tms/shipments");
        assertEquals(3, bizCalls.size(), "two retries after two 5xx, succeed on the third");
        for (FakeHttpClient.Call c : bizCalls) {
            assertArrayEquals(bizCalls.get(0).body, c.body, "retries replay the same body");
        }
        assertEquals("shp_retry_ok", ((Map<String, Object>) res.getData()).get("shipment_id"));
    }

    static Stream<Map<String, Object>> notReplaySafeBodies() {
        List<Object> missing = new ArrayList<>();
        missing.add(mapOf("reference_no", "REF-1"));
        missing.add(mapOf("product_code", "EXP"));
        List<Object> blank = new ArrayList<>();
        blank.add(mapOf("reference_no", "REF-1"));
        blank.add(mapOf("reference_no", "   "));
        List<Object> nonString = new ArrayList<>();
        nonString.add(mapOf("reference_no", 123));
        return Stream.of(
                mapOf("shipments", missing),
                mapOf("shipments", blank),
                mapOf("shipments", nonString),
                mapOf("shipments", Collections.emptyList()),
                mapOf("reference_no", "REF-1"));
    }

    @ParameterizedTest
    @MethodSource("notReplaySafeBodies")
    void fiveXXNotRetriedWithoutReferenceNoOnEveryEntry(Map<String, Object> body) {
        FakeHttpClient http = new FakeHttpClient();
        FakeClock clock = new FakeClock();
        http.add("POST", "/oauth/token", 200, mapOf("access_token", "tk", "token_type", "Bearer", "expires_in", 3600));
        Map<String, String> retryHdr = new LinkedHashMap<>();
        retryHdr.put("Retry-After", "0");
        http.add("POST", "/tms/shipments", 503,
                "{\"error_code\":\"upstream_unavailable\"}".getBytes(StandardCharsets.UTF_8), retryHdr);

        FlowabbitClient client = FlowabbitClient.builder()
                .clientId("cid").clientSecret("secret")
                .baseUrl("https://api.example.test")
                .httpClient(http).clock(clock).build();

        assertFalse(ShipmentsResource.allEntriesHaveReferenceNo(body));
        assertThrows(FlowabbitServerError.class, () -> client.tms().shipments().create(body));
        assertEquals(1, filter(http.calls, "/tms/shipments").size(),
                "POST without reference_no on every entry is not replay-safe");
    }

    @Test
    void modifyPostsToModifyPathAndIsNeverRetried() {
        FakeHttpClient http = new FakeHttpClient();
        FakeClock clock = new FakeClock();
        http.add("POST", "/oauth/token", 200, mapOf("access_token", "tk", "token_type", "Bearer", "expires_in", 3600));
        Map<String, String> retryHdr = new LinkedHashMap<>();
        retryHdr.put("Retry-After", "0");
        http.add("POST", "/tms/shipments/modify", 503,
                "{\"error_code\":\"upstream_unavailable\"}".getBytes(StandardCharsets.UTF_8), retryHdr);

        FlowabbitClient client = FlowabbitClient.builder()
                .clientId("cid").clientSecret("secret")
                .baseUrl("https://api.example.test")
                .httpClient(http).clock(clock).build();

        assertThrows(FlowabbitServerError.class,
                () -> client.tms().shipments().modify(mapOf("reference_no", "REF-1", "selected_rate_id", "rate_x")));
        List<FakeHttpClient.Call> modifyCalls = filter(http.calls, "/tms/shipments/modify");
        assertEquals(1, modifyCalls.size(), "modify must not be retried automatically");
        assertEquals("https://api.example.test/api/v1/tms/shipments/modify", modifyCalls.get(0).url);
    }

    @Test
    void baseUrlIsRequired() {
        IllegalArgumentException exc = assertThrows(IllegalArgumentException.class, () ->
                FlowabbitClient.builder().clientId("cid").clientSecret("secret").build());
        assertTrue(exc.getMessage().contains("baseUrl"));
    }

    @Test
    void emptyBaseUrlRejected() {
        IllegalArgumentException exc = assertThrows(IllegalArgumentException.class, () ->
                FlowabbitClient.builder().clientId("cid").clientSecret("secret").baseUrl("").build());
        assertTrue(exc.getMessage().contains("baseUrl is required"));
    }

    @Test
    void trailingSlashOnBaseUrlIsDropped() {
        FakeHttpClient http = new FakeHttpClient();
        http.add("POST", "/oauth/token", 200, mapOf("access_token", "tk", "token_type", "Bearer", "expires_in", 3600));
        http.add("POST", "/tms/shipments", 200, mapOf("ok", true));

        FlowabbitClient client = FlowabbitClient.builder()
                .clientId("cid").clientSecret("secret")
                .baseUrl("https://api.example.test/")
                .httpClient(http).clock(new FakeClock()).build();
        client.tms().shipments().create(shipments("REF-1"));

        assertEquals(Arrays.asList(
                "https://api.example.test/api/v1/oauth/token",
                "https://api.example.test/api/v1/tms/shipments"),
                http.calls.stream().map(c -> c.url).collect(Collectors.toList()));
    }

    /**
     * baseUrl is the domain; a path (such as the old /v1 or /api/v1) is
     * rejected at construction time instead of producing /api/v1/api/v1/...
     */
    @ParameterizedTest
    @MethodSource("baseUrlsWithMoreThanADomain")
    void baseUrlMustBeDomainOnly(String baseUrl) {
        FakeHttpClient http = new FakeHttpClient();
        IllegalArgumentException exc = assertThrows(IllegalArgumentException.class, () ->
                FlowabbitClient.builder().clientId("cid").clientSecret("secret")
                        .baseUrl(baseUrl).httpClient(http).clock(new FakeClock()).build());
        assertTrue(exc.getMessage().contains("domain only"), exc.getMessage());
        assertTrue(http.calls.isEmpty());
    }

    static Stream<String> baseUrlsWithMoreThanADomain() {
        return Stream.of(
                "https://api.example.test/api/v1",
                "https://api.example.test/v1/",
                "https://api.example.test?x=1",
                "api.example.test");
    }

    static Map<String, Object> shipments(String... refs) {
        List<Object> entries = new ArrayList<>();
        for (String ref : refs) {
            entries.add(mapOf("reference_no", ref, "product_code", "EXP"));
        }
        return mapOf("shipments", entries);
    }

    private static Map<String, Object> mapOf(Object... kv) {
        if (kv.length % 2 != 0) {
            throw new IllegalArgumentException("kv pairs");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private static List<FakeHttpClient.Call> filter(List<FakeHttpClient.Call> calls, String suffix) {
        return calls.stream().filter(c -> c.url.endsWith(suffix)).collect(Collectors.toList());
    }
}
