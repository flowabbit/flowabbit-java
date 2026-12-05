package com.flowabbit.runtime;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Retry decisions + backoff calculation for replay-safe requests.
 *
 * <p>Semantics (shared by the Java, Python, PHP and Go SDKs):
 * {@code maxRetries} is the <b>retry count</b>, NOT the total attempt count.
 * Total attempts = {@code maxRetries + 1}.
 *
 * <pre>
 *   maxRetries  retries  total attempts
 *   0           0        1
 *   1           1        2
 *   3 default   3        4
 *   N           N        N + 1
 * </pre>
 *
 * <p>Cross-language alignment (Python / PHP / Go keep the same boundary).
 * See {@code RetryPolicyTest#maxRetriesBoundaryTotalAttempts} for the
 * regression test that locks this.
 */
public final class RetryPolicy {

    private static final Set<String> IDEMPOTENT_METHODS;
    static {
        IDEMPOTENT_METHODS = new HashSet<>();
        IDEMPOTENT_METHODS.add("GET");
        IDEMPOTENT_METHODS.add("HEAD");
        IDEMPOTENT_METHODS.add("DELETE");
        IDEMPOTENT_METHODS.add("OPTIONS");
    }

    private final int maxRetries;
    private final double initialBackoffSeconds;
    private final double maxBackoffSeconds;
    private final boolean respectRetryAfter;
    private final boolean respectRateLimitReset;
    private final boolean jitter;

    public RetryPolicy() {
        this(3, 0.5, 30.0, true, true, true);
    }

    public RetryPolicy(int maxRetries) {
        this(maxRetries, 0.5, 30.0, true, true, true);
    }

    public RetryPolicy(int maxRetries,
                       double initialBackoffSeconds,
                       double maxBackoffSeconds,
                       boolean respectRetryAfter,
                       boolean respectRateLimitReset,
                       boolean jitter) {
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must be >= 0");
        }
        if (initialBackoffSeconds <= 0) {
            throw new IllegalArgumentException("initialBackoffSeconds must be > 0");
        }
        if (maxBackoffSeconds < initialBackoffSeconds) {
            throw new IllegalArgumentException("maxBackoffSeconds must be >= initialBackoffSeconds");
        }
        this.maxRetries = maxRetries;
        this.initialBackoffSeconds = initialBackoffSeconds;
        this.maxBackoffSeconds = maxBackoffSeconds;
        this.respectRetryAfter = respectRetryAfter;
        this.respectRateLimitReset = respectRateLimitReset;
        this.jitter = jitter;
    }

    public int getMaxRetries() {
        return maxRetries;
    }

    /**
     * Decide whether to retry after a failed attempt.
     *
     * @param attempt           1-based index of the attempt that just failed
     * @param method            HTTP method
     * @param replaySafe        a replay cannot duplicate side effects, so a
     *                          non-idempotent method (POST) may be retried;
     *                          {@code POST /tms/shipments} sets it when every
     *                          entry carries a non-blank {@code reference_no}
     * @param statusCode        HTTP status, or {@code null} on network error
     * @param networkError      {@code true} if no HTTP response was received
     */
    public boolean shouldRetry(int attempt,
                                String method,
                                boolean replaySafe,
                                Integer statusCode,
                                boolean networkError) {
        if (attempt > maxRetries) {
            return false;
        }
        String methodUpper = method == null ? "" : method.toUpperCase();
        if (!IDEMPOTENT_METHODS.contains(methodUpper) && !replaySafe) {
            return false;
        }
        if (networkError) {
            return true;
        }
        if (statusCode == null) {
            return false;
        }
        if (statusCode == 429) {
            return true;
        }
        return statusCode >= 500 && statusCode < 600;
    }

    /**
     * Compute sleep before the next attempt.
     *
     * <p>Priority: {@code Retry-After} &gt; {@code RateLimit-Reset} &gt;
     * exponential backoff + jitter. Capped at {@code maxBackoffSeconds}.
     *
     * @param attempt 1-based index of the attempt that just failed
     * @param headers response headers (case-insensitive lookup); may be {@code null}
     * @param now     epoch seconds (used to compute delta when Retry-After is an HTTP-date)
     */
    public double nextDelaySeconds(int attempt, Map<String, String> headers, double now) {
        if (headers != null && respectRetryAfter) {
            String raw = ciGet(headers, "Retry-After");
            Double retryAfter = parseRetryAfter(raw, now);
            if (retryAfter != null) {
                return clamp(retryAfter);
            }
        }
        if (headers != null && respectRateLimitReset) {
            Integer reset = parseInt(ciGet(headers, "RateLimit-Reset"));
            if (reset == null) {
                reset = parseInt(ciGet(headers, "X-RateLimit-Reset"));
            }
            if (reset != null && reset > 0) {
                return clamp((double) reset);
            }
        }
        int exp = Math.max(0, attempt - 1);
        double base = initialBackoffSeconds * Math.pow(2, exp);
        if (base > maxBackoffSeconds) {
            base = maxBackoffSeconds;
        }
        if (jitter) {
            base = base * (0.5 + ThreadLocalRandom.current().nextDouble() * 0.5);
        }
        return clamp(base);
    }

    private double clamp(double value) {
        if (value < 0) {
            return 0.0;
        }
        return Math.min(value, maxBackoffSeconds);
    }

    private static String ciGet(Map<String, String> headers, String name) {
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(name)) {
                return e.getValue();
            }
        }
        return null;
    }

    private static Integer parseInt(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(trimmed);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Double parseRetryAfter(String value, double now) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.matches("\\d+")) {
            return Double.parseDouble(trimmed);
        }
        try {
            ZonedDateTime zdt = ZonedDateTime.parse(trimmed, DateTimeFormatter.RFC_1123_DATE_TIME);
            double delta = zdt.toEpochSecond() - now;
            return Math.max(0.0, delta);
        } catch (Exception e) {
            return null;
        }
    }
}
