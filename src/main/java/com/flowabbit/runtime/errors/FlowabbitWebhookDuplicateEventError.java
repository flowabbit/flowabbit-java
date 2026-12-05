package com.flowabbit.runtime.errors;

/**
 * Webhook event already processed (reported by the dedup hook).
 *
 * <p>Duplicate delivery is normal idempotent behaviour,
 * not an auth or signature failure. Callers should typically log + ACK 200
 * and move on. Does <b>not</b> inherit from
 * {@link FlowabbitWebhookSignatureError}.
 */
public class FlowabbitWebhookDuplicateEventError extends FlowabbitError {

    private final String eventId;
    private final String eventType;
    private final long timestamp;

    public FlowabbitWebhookDuplicateEventError(String eventId, String eventType, long timestamp) {
        super("duplicate webhook event: " + eventId + " (" + eventType + ")");
        this.eventId = eventId;
        this.eventType = eventType;
        this.timestamp = timestamp;
    }

    public String getEventId() {
        return eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public long getTimestamp() {
        return timestamp;
    }
}
