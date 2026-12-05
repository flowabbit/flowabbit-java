package com.flowabbit.runtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowabbit.runtime.errors.FlowabbitWebhookDuplicateEventError;
import com.flowabbit.runtime.errors.FlowabbitWebhookSignatureError;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Webhook verifier — Standard Webhooks signatures, ±skew check, optional
 * dedup hook.
 *
 * <p>The SDK is <b>stateless</b>.
 * {@code event_id} 30-day dedup is the customer's responsibility — pass a
 * {@code Predicate<String>} that returns {@code true} when the event was
 * already processed (caller should skip / ACK 200).
 *
 * <p>Deliveries follow the Standard Webhooks specification
 * (https://www.standardwebhooks.com); header lookup is case-insensitive:
 * <ul>
 *   <li>{@code webhook-id}        — event id, stable across retries (dedup key)</li>
 *   <li>{@code webhook-timestamp} — unix seconds at delivery time</li>
 *   <li>{@code webhook-signature} — space-separated {@code v1,<base64>} signatures, each
 *       HMAC-SHA256 over {@code {webhook-id}.{webhook-timestamp}.{raw body}} keyed with the
 *       base64-decoded secret after {@code whsec_}; during a secret rotation both secrets sign</li>
 *   <li>{@code X-Flowabbit-Event} — routing convenience, not signed; the verified event type
 *       is taken from the signed body's {@code event_type}</li>
 * </ul>
 */
public final class WebhookVerifier {

    public static final String HEADER_ID = "webhook-id";
    public static final String HEADER_TIMESTAMP = "webhook-timestamp";
    public static final String HEADER_SIGNATURE = "webhook-signature";
    public static final String HEADER_EVENT_TYPE = "X-Flowabbit-Event";
    private static final String SECRET_PREFIX = "whsec_";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final byte[] key;
    private final int skewSeconds;
    private final Predicate<String> dedupHook;
    private final Clock clock;

    public WebhookVerifier(String secret) {
        this(secret, 300, null, new SystemClock());
    }

    public WebhookVerifier(String secret, int skewSeconds, Predicate<String> dedupHook, Clock clock) {
        if (secret == null || secret.isEmpty()) {
            throw new IllegalArgumentException("secret is required");
        }
        if (!secret.startsWith(SECRET_PREFIX)) {
            throw new IllegalArgumentException("secret must be whsec_<base64>");
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(secret.substring(SECRET_PREFIX.length()));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("secret must be whsec_<base64>", e);
        }
        if (decoded.length < 24 || decoded.length > 64) {
            throw new IllegalArgumentException("secret must decode to 24-64 bytes");
        }
        if (skewSeconds < 0) {
            throw new IllegalArgumentException("skewSeconds must be >= 0");
        }
        this.key = decoded;
        this.skewSeconds = skewSeconds;
        this.dedupHook = dedupHook;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Verify signature + skew, optionally call the dedup hook.
     *
     * @throws FlowabbitWebhookSignatureError       missing header, bad signature, timestamp skew,
     *                                               or a signed body without {@code event_type}
     * @throws FlowabbitWebhookDuplicateEventError  dedup hook reported event already processed
     */
    public WebhookEvent verify(Map<String, String> headers, byte[] rawBody) {
        String eventId = ciGet(headers, HEADER_ID);
        String tsStr = ciGet(headers, HEADER_TIMESTAMP);
        String signature = ciGet(headers, HEADER_SIGNATURE);
        requireHeader(eventId, HEADER_ID);
        requireHeader(tsStr, HEADER_TIMESTAMP);
        requireHeader(signature, HEADER_SIGNATURE);

        long timestamp;
        try {
            timestamp = Long.parseLong(tsStr);
        } catch (NumberFormatException e) {
            throw new FlowabbitWebhookSignatureError("invalid timestamp: " + tsStr);
        }
        long now = (long) clock.time();
        if (Math.abs(now - timestamp) > skewSeconds) {
            throw new FlowabbitWebhookSignatureError(
                    "timestamp skew exceeds " + skewSeconds + "s (server=" + now + " delivery=" + timestamp + ")");
        }

        byte[] body = rawBody == null ? new byte[0] : rawBody;
        byte[] expected = ("v1," + computeSignature(eventId, tsStr, body)).getBytes(StandardCharsets.US_ASCII);
        boolean matched = false;
        for (String candidate : signature.split(" ")) {
            if (MessageDigest.isEqual(expected, candidate.getBytes(StandardCharsets.US_ASCII))) {
                matched = true;
            }
        }
        if (!matched) {
            throw new FlowabbitWebhookSignatureError("signature mismatch");
        }

        Object payload = null;
        if (body.length > 0) {
            try {
                payload = MAPPER.readValue(body, Object.class);
            } catch (Exception ignored) {
                payload = null;
            }
        }
        Object eventType = payload instanceof Map ? ((Map<?, ?>) payload).get("event_type") : null;
        if (!(eventType instanceof String) || ((String) eventType).isEmpty()) {
            throw new FlowabbitWebhookSignatureError("signed body has no event_type");
        }

        if (dedupHook != null && dedupHook.test(eventId)) {
            throw new FlowabbitWebhookDuplicateEventError(eventId, (String) eventType, timestamp);
        }
        return new WebhookEvent(eventId, (String) eventType, timestamp, body, payload);
    }

    private static void requireHeader(String value, String name) {
        if (value == null || value.isEmpty()) {
            throw new FlowabbitWebhookSignatureError("missing header: " + name);
        }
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

    private String computeSignature(String eventId, String timestamp, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            mac.update((eventId + "." + timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(mac.doFinal(body));
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 unavailable on this JVM", e);
        }
    }
}
