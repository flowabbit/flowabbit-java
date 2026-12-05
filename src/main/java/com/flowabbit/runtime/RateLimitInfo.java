package com.flowabbit.runtime;

import java.util.Map;

/**
 * Parsed rate-limit metadata. Any field may be {@code null} when the
 * corresponding header was absent: the server sends RFC 9333
 * {@code RateLimit-*} headers only when it has a quota decision for the
 * request, so any subset may be present.
 *
 * <p>Legacy {@code X-RateLimit-*} headers accepted as per-field fallbacks.
 */
public final class RateLimitInfo {

    private final Integer limit;
    private final Integer remaining;
    private final Integer reset;
    private final String policy;

    public RateLimitInfo(Integer limit, Integer remaining, Integer reset, String policy) {
        this.limit = limit;
        this.remaining = remaining;
        this.reset = reset;
        this.policy = policy;
    }

    public static RateLimitInfo empty() {
        return new RateLimitInfo(null, null, null, null);
    }

    /** Parse {@code RateLimit-*} (RFC 9333) with {@code X-RateLimit-*} fallback per field. */
    public static RateLimitInfo fromHeaders(Map<String, String> headers) {
        Integer limit = parseInt(ciGet(headers, "RateLimit-Limit"));
        if (limit == null) {
            limit = parseInt(ciGet(headers, "X-RateLimit-Limit"));
        }
        Integer remaining = parseInt(ciGet(headers, "RateLimit-Remaining"));
        if (remaining == null) {
            remaining = parseInt(ciGet(headers, "X-RateLimit-Remaining"));
        }
        Integer reset = parseInt(ciGet(headers, "RateLimit-Reset"));
        if (reset == null) {
            reset = parseInt(ciGet(headers, "X-RateLimit-Reset"));
        }
        String policy = ciGet(headers, "RateLimit-Policy");
        if (policy == null || policy.isEmpty()) {
            policy = ciGet(headers, "X-RateLimit-Policy");
        }
        return new RateLimitInfo(limit, remaining, reset, policy);
    }

    public Integer getLimit() {
        return limit;
    }

    public Integer getRemaining() {
        return remaining;
    }

    public Integer getReset() {
        return reset;
    }

    public String getPolicy() {
        return policy;
    }

    /** @return {@code true} if at least one {@code RateLimit-*} field was parsed. */
    public boolean isPresent() {
        return limit != null || remaining != null || reset != null || policy != null;
    }

    private static String ciGet(Map<String, String> headers, String name) {
        if (headers == null) {
            return null;
        }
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
}
