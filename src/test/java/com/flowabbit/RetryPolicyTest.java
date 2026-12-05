package com.flowabbit;

import com.flowabbit.http.HttpResponse;
import com.flowabbit.runtime.RetryPolicy;
import com.flowabbit.runtime.errors.FlowabbitServerError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetryPolicyTest {

    @Test
    void maxRetriesZeroNeverRetries() {
        RetryPolicy policy = new RetryPolicy(0);
        assertFalse(policy.shouldRetry(1, "GET", false, 503, false));
    }

    @Test
    void postNotReplaySafeNotRetried() {
        RetryPolicy policy = new RetryPolicy(3);
        assertFalse(policy.shouldRetry(1, "POST", false, 503, false));
    }

    @Test
    void replaySafePostRetries5xx() {
        RetryPolicy policy = new RetryPolicy(3);
        assertTrue(policy.shouldRetry(1, "POST", true, 503, false));
    }

    @Test
    void replaySafePostRetriesNetworkError() {
        RetryPolicy policy = new RetryPolicy(3);
        assertTrue(policy.shouldRetry(1, "POST", true, null, true));
    }

    @Test
    void postNotReplaySafeNetworkErrorNotRetried() {
        RetryPolicy policy = new RetryPolicy(3);
        assertFalse(policy.shouldRetry(1, "POST", false, null, true));
    }

    @Test
    void replaySafePost4xxNotRetried() {
        RetryPolicy policy = new RetryPolicy(3);
        for (int code : new int[] {400, 409, 422}) {
            assertFalse(policy.shouldRetry(1, "POST", true, code, false), "status " + code);
        }
    }

    @Test
    void rateLimit429RetriesOnGet() {
        RetryPolicy policy = new RetryPolicy(3);
        assertTrue(policy.shouldRetry(1, "GET", false, 429, false));
    }

    @Test
    void fourXxOtherThan429NotRetried() {
        RetryPolicy policy = new RetryPolicy(3);
        for (int code : new int[]{400, 401, 403, 404, 422}) {
            assertFalse(policy.shouldRetry(1, "GET", false, code, false), "status " + code);
        }
    }

    @Test
    void networkErrorRetriesIdempotent() {
        RetryPolicy policy = new RetryPolicy(3);
        assertTrue(policy.shouldRetry(1, "GET", false, null, true));
    }

    @Test
    void retryAfterSecondsHonored() {
        RetryPolicy policy = new RetryPolicy(3, 0.5, 30.0, true, true, false);
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Retry-After", "7");
        assertEquals(7.0, policy.nextDelaySeconds(1, h, 0));
    }

    @Test
    void rateLimitResetUsedWhenNoRetryAfter() {
        RetryPolicy policy = new RetryPolicy(3, 0.5, 30.0, true, true, false);
        Map<String, String> h = new LinkedHashMap<>();
        h.put("RateLimit-Reset", "12");
        assertEquals(12.0, policy.nextDelaySeconds(1, h, 0));
    }

    @Test
    void retryAfterWinsOverRateLimitReset() {
        RetryPolicy policy = new RetryPolicy(3, 0.5, 30.0, true, true, false);
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Retry-After", "3");
        h.put("RateLimit-Reset", "30");
        assertEquals(3.0, policy.nextDelaySeconds(1, h, 0));
    }

    @Test
    void exponentialBackoffWhenNoHints() {
        RetryPolicy policy = new RetryPolicy(3, 0.5, 30.0, true, true, false);
        Map<String, String> empty = new LinkedHashMap<>();
        assertEquals(0.5, policy.nextDelaySeconds(1, empty, 0));
        assertEquals(1.0, policy.nextDelaySeconds(2, empty, 0));
        assertEquals(2.0, policy.nextDelaySeconds(3, empty, 0));
    }

    @Test
    void backoffClampsToMax() {
        RetryPolicy policy = new RetryPolicy(20, 1.0, 5.0, true, true, false);
        assertEquals(5.0, policy.nextDelaySeconds(20, new LinkedHashMap<>(), 0));
    }

    @Test
    void retryAfterClampedToMaxBackoff() {
        RetryPolicy policy = new RetryPolicy(3, 0.5, 10.0, true, true, false);
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Retry-After", "999");
        assertEquals(10.0, policy.nextDelaySeconds(1, h, 0));
    }

    @Test
    void invalidConstructorArgs() {
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(-1));
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(3, 0.0, 30.0, true, true, false));
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(3, 5.0, 1.0, true, true, false));
    }

    static Stream<Arguments> boundaryProvider() {
        return Stream.of(
                Arguments.of(0, 1),
                Arguments.of(1, 2),
                Arguments.of(2, 3),
                Arguments.of(3, 4),
                Arguments.of(5, 6)
        );
    }

    /** Regression: max_retries=N → N+1 total business calls. */
    @ParameterizedTest
    @MethodSource("boundaryProvider")
    void maxRetriesBoundaryTotalAttempts(int maxRetries, int expectedTotalCalls) {
        FakeHttpClient http = new FakeHttpClient();
        FakeClock clock = new FakeClock();
        Map<String, Object> tokenOk = new LinkedHashMap<>();
        tokenOk.put("access_token", "tk");
        tokenOk.put("token_type", "Bearer");
        tokenOk.put("expires_in", 3600);
        http.add("POST", "/oauth/token", 200, tokenOk);
        Map<String, String> retryHdr = new LinkedHashMap<>();
        retryHdr.put("Retry-After", "0");
        // single-response repeats indefinitely (FakeHttpClient.add)
        http.add("POST", "/tms/shipments", 503,
                "{\"error_code\":\"upstream_unavailable\"}".getBytes(StandardCharsets.UTF_8), retryHdr);

        FlowabbitClient client = FlowabbitClient.builder()
                .clientId("cid").clientSecret("secret")
                .baseUrl("https://api.example.test")
                .maxRetries(maxRetries)
                .httpClient(http).clock(clock).build();

        Map<String, Object> body = SmokeCreateShipmentTest.shipments("REF-1");
        assertThrows(FlowabbitServerError.class, () -> client.tms().shipments().create(body));

        long bizCalls = http.calls.stream().filter(c -> c.url.endsWith("/tms/shipments")).count();
        assertEquals(expectedTotalCalls, bizCalls,
                "max_retries=" + maxRetries + " should produce " + expectedTotalCalls
                + " total calls (1 initial + " + maxRetries + " retries)");
    }
}
