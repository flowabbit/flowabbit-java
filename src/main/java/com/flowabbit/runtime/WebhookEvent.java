package com.flowabbit.runtime;

/**
 * Verified webhook event value object.
 *
 * <p>{@code payload} is typed as {@link Object} (parsed JSON: Map / List /
 * null) rather than one of the {@code WebhookEvent*Payload} schemas, so new
 * event types and fields never break decoding.
 */
public final class WebhookEvent {

    private final String eventId;
    private final String eventType;
    private final long timestamp;
    private final byte[] rawBody;
    private final Object payload;

    public WebhookEvent(String eventId, String eventType, long timestamp, byte[] rawBody, Object payload) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.timestamp = timestamp;
        this.rawBody = rawBody == null ? new byte[0] : rawBody;
        this.payload = payload;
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

    public byte[] getRawBody() {
        return rawBody;
    }

    /** @return parsed JSON body — Map / List / null. */
    public Object getPayload() {
        return payload;
    }
}
