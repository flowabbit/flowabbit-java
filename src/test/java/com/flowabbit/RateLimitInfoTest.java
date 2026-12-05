package com.flowabbit;

import com.flowabbit.runtime.RateLimitInfo;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitInfoTest {

    @Test
    void rfc9333FullSet() {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("RateLimit-Limit", "100");
        h.put("RateLimit-Remaining", "57");
        h.put("RateLimit-Reset", "30");
        h.put("RateLimit-Policy", "100;w=60");
        RateLimitInfo info = RateLimitInfo.fromHeaders(h);
        assertEquals(100, info.getLimit());
        assertEquals(57, info.getRemaining());
        assertEquals(30, info.getReset());
        assertEquals("100;w=60", info.getPolicy());
        assertTrue(info.isPresent());
    }

    @Test
    void legacyXRateLimitFallbackPerField() {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("X-RateLimit-Limit", "50");
        h.put("X-RateLimit-Remaining", "10");
        h.put("X-RateLimit-Reset", "120");
        RateLimitInfo info = RateLimitInfo.fromHeaders(h);
        assertEquals(50, info.getLimit());
        assertEquals(10, info.getRemaining());
        assertEquals(120, info.getReset());
        assertNull(info.getPolicy());
    }

    @Test
    void rfc9333WinsOverLegacyWhenBothPresent() {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("RateLimit-Limit", "100");
        h.put("X-RateLimit-Limit", "50");
        assertEquals(100, RateLimitInfo.fromHeaders(h).getLimit());
    }

    @Test
    void missingHeadersReturnsAllNull() {
        RateLimitInfo info = RateLimitInfo.fromHeaders(new LinkedHashMap<>());
        assertNull(info.getLimit());
        assertNull(info.getRemaining());
        assertNull(info.getReset());
        assertNull(info.getPolicy());
        assertFalse(info.isPresent());
    }

    @Test
    void partialHeadersOnlyPolicy() {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("RateLimit-Policy", "fail-open");
        RateLimitInfo info = RateLimitInfo.fromHeaders(h);
        assertEquals("fail-open", info.getPolicy());
        assertNull(info.getLimit());
        assertNull(info.getRemaining());
        assertNull(info.getReset());
    }

    @Test
    void caseInsensitiveParsing() {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("ratelimit-limit", "200");
        h.put("RateLimit-REMAINING", "150");
        RateLimitInfo info = RateLimitInfo.fromHeaders(h);
        assertEquals(200, info.getLimit());
        assertEquals(150, info.getRemaining());
    }

    @Test
    void nonIntegerValuesSilentlyDropped() {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("RateLimit-Limit", "abc");
        h.put("RateLimit-Reset", "12");
        RateLimitInfo info = RateLimitInfo.fromHeaders(h);
        assertNull(info.getLimit());
        assertEquals(12, info.getReset());
    }
}
