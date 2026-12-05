package com.flowabbit;

import com.flowabbit.runtime.WebhookEvent;
import com.flowabbit.runtime.WebhookVerifier;
import com.flowabbit.runtime.errors.FlowabbitWebhookDuplicateEventError;
import com.flowabbit.runtime.errors.FlowabbitWebhookSignatureError;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebhookVerifierTest {

    // Standard Webhooks specification test vector.
    private static final String SPEC_SECRET = "whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";
    private static final String SPEC_ID = "msg_p5jXN8AQM9LWM0D4loKWxJek";
    private static final long SPEC_TS = 1614265330L;
    private static final String SPEC_BODY = "{\"test\": 2432232314}";
    private static final String SPEC_SIGNATURE = "v1,g0hM9SsE+OTPJTGt/tmIKtSyZlE3uFJELVlNIOLJ1OE=";
    private static final String OTHER_SECRET = "whsec_AQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRobHB0eHyA=";
    private static final byte[] BODY =
            "{\"event_type\":\"shipment.delivered\",\"shipment_id\":\"shp_1\"}".getBytes(StandardCharsets.UTF_8);

    private static String sign(String secret, String id, long ts, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(Base64.getDecoder().decode(secret.substring("whsec_".length())), "HmacSHA256"));
            mac.update((id + "." + ts + ".").getBytes(StandardCharsets.UTF_8));
            return "v1," + Base64.getEncoder().encodeToString(mac.doFinal(body));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static Map<String, String> signed(byte[] body, long ts) {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("webhook-id", "evt_abc123");
        h.put("webhook-timestamp", String.valueOf(ts));
        h.put("webhook-signature", sign(SPEC_SECRET, "evt_abc123", ts, body));
        h.put("X-Flowabbit-Event", "shipment.delivered");
        return h;
    }

    @Test
    void specVectorSignature() {
        assertEquals(SPEC_SIGNATURE, sign(SPEC_SECRET, SPEC_ID, SPEC_TS, SPEC_BODY.getBytes(StandardCharsets.UTF_8)));
        WebhookVerifier verifier = new WebhookVerifier(SPEC_SECRET, 300, null, new FakeClock(SPEC_TS));
        Map<String, String> h = new LinkedHashMap<>();
        h.put("webhook-id", SPEC_ID);
        h.put("webhook-timestamp", String.valueOf(SPEC_TS));
        h.put("webhook-signature", SPEC_SIGNATURE);
        FlowabbitWebhookSignatureError e = assertThrows(FlowabbitWebhookSignatureError.class,
                () -> verifier.verify(h, SPEC_BODY.getBytes(StandardCharsets.UTF_8)));
        assertTrue(e.getMessage().contains("no event_type"), "vector verifies; body without event_type rejected after it");
    }

    @Test
    void validSignatureAccepted() {
        FakeClock clock = new FakeClock();
        WebhookEvent event = new WebhookVerifier(SPEC_SECRET, 300, null, clock).verify(signed(BODY, (long) clock.time()), BODY);
        assertEquals("evt_abc123", event.getEventId());
        assertEquals("shipment.delivered", event.getEventType());
    }

    @Test
    void anyOfSpaceSeparatedSignaturesAccepted() {
        FakeClock clock = new FakeClock();
        long ts = (long) clock.time();
        Map<String, String> h = signed(BODY, ts);
        h.put("webhook-signature", sign(OTHER_SECRET, "evt_abc123", ts, BODY) + " " + h.get("webhook-signature"));
        assertEquals("evt_abc123", new WebhookVerifier(SPEC_SECRET, 300, null, clock).verify(h, BODY).getEventId());
        assertEquals("evt_abc123", new WebhookVerifier(OTHER_SECRET, 300, null, clock).verify(h, BODY).getEventId());
    }

    @Test
    void badSignatureRejected() {
        FakeClock clock = new FakeClock();
        long ts = (long) clock.time();
        WebhookVerifier verifier = new WebhookVerifier(SPEC_SECRET, 300, null, clock);
        List<Map<String, String>> cases = new ArrayList<>();
        for (int i = 0; i < 3; i++) cases.add(signed(BODY, ts));
        cases.get(0).put("webhook-signature", sign(OTHER_SECRET, "evt_abc123", ts, BODY));
        cases.get(1).put("webhook-id", "evt_other");
        cases.get(2).put("webhook-timestamp", String.valueOf(ts - 1));
        for (Map<String, String> h : cases) {
            FlowabbitWebhookSignatureError e = assertThrows(FlowabbitWebhookSignatureError.class, () -> verifier.verify(h, BODY));
            assertTrue(e.getMessage().contains("signature mismatch"));
        }
        byte[] tampered = new String(BODY, StandardCharsets.UTF_8).replace("shp_1", "shp_2").getBytes(StandardCharsets.UTF_8);
        assertThrows(FlowabbitWebhookSignatureError.class, () -> verifier.verify(signed(BODY, ts), tampered));
    }

    @Test
    void timestampSkewRejected() {
        FakeClock clock = new FakeClock();
        WebhookVerifier verifier = new WebhookVerifier(SPEC_SECRET, 300, null, clock);
        for (long delta : new long[] {-301, 301}) {
            FlowabbitWebhookSignatureError e = assertThrows(FlowabbitWebhookSignatureError.class,
                    () -> verifier.verify(signed(BODY, (long) clock.time() + delta), BODY));
            assertTrue(e.getMessage().contains("skew"));
        }
        verifier.verify(signed(BODY, (long) clock.time() - 300), BODY);
    }

    @Test
    void missingHeaderRejected() {
        FakeClock clock = new FakeClock();
        WebhookVerifier verifier = new WebhookVerifier(SPEC_SECRET, 300, null, clock);
        for (String name : new String[] {"webhook-id", "webhook-timestamp", "webhook-signature"}) {
            Map<String, String> h = signed(BODY, (long) clock.time());
            h.remove(name);
            FlowabbitWebhookSignatureError e = assertThrows(FlowabbitWebhookSignatureError.class, () -> verifier.verify(h, BODY));
            assertEquals("missing header: " + name, e.getMessage());
        }
    }

    @Test
    void legacyHeadersAreNotAccepted() {
        FakeClock clock = new FakeClock();
        Map<String, String> h = new LinkedHashMap<>();
        h.put("X-Flowabbit-Signature", "deadbeef");
        h.put("X-Flowabbit-Timestamp", String.valueOf((long) clock.time()));
        h.put("X-Flowabbit-Event-Id", "evt_abc123");
        h.put("X-Flowabbit-Event", "shipment.delivered");
        assertThrows(FlowabbitWebhookSignatureError.class, () -> new WebhookVerifier(SPEC_SECRET, 300, null, clock).verify(h, BODY));
    }

    @Test
    void eventTypeComesFromSignedBody() {
        FakeClock clock = new FakeClock();
        WebhookVerifier verifier = new WebhookVerifier(SPEC_SECRET, 300, null, clock);
        Map<String, String> h = signed(BODY, (long) clock.time());
        h.put("X-Flowabbit-Event", "spoofed.event");
        assertEquals("shipment.delivered", verifier.verify(h, BODY).getEventType());
        h.remove("X-Flowabbit-Event");
        assertEquals("shipment.delivered", verifier.verify(h, BODY).getEventType());
    }

    @Test
    void dedupHookRaisesDuplicateEventError() {
        FakeClock clock = new FakeClock();
        List<String> seen = new ArrayList<>();
        WebhookVerifier verifier = new WebhookVerifier(SPEC_SECRET, 300, id -> { seen.add(id); return true; }, clock);
        FlowabbitWebhookDuplicateEventError e = assertThrows(FlowabbitWebhookDuplicateEventError.class,
                () -> verifier.verify(signed(BODY, (long) clock.time()), BODY));
        assertEquals("evt_abc123", e.getEventId());
        assertEquals("shipment.delivered", e.getEventType());
        assertEquals((long) clock.time(), e.getTimestamp());
        assertEquals(List.of("evt_abc123"), seen);
        assertFalse(FlowabbitWebhookSignatureError.class.isAssignableFrom(FlowabbitWebhookDuplicateEventError.class));
        assertFalse(FlowabbitWebhookDuplicateEventError.class.isAssignableFrom(FlowabbitWebhookSignatureError.class));
        assertEquals("evt_abc123",
                new WebhookVerifier(SPEC_SECRET, 300, id -> false, clock).verify(signed(BODY, (long) clock.time()), BODY).getEventId());
    }

    @Test
    void caseInsensitiveHeaders() {
        FakeClock clock = new FakeClock();
        Map<String, String> h = new LinkedHashMap<>();
        signed(BODY, (long) clock.time()).forEach((k, v) -> h.put(k.toUpperCase(), v));
        assertEquals("evt_abc123", new WebhookVerifier(SPEC_SECRET, 300, null, clock).verify(h, BODY).getEventId());
    }

    @Test
    void invalidSecretRejected() {
        String shortSecret = "whsec_" + Base64.getEncoder().encodeToString(new byte[23]);
        for (String secret : new String[] {"", "plain-secret", "whsec_not*base64", shortSecret}) {
            assertThrows(IllegalArgumentException.class, () -> new WebhookVerifier(secret));
        }
    }
}
