package com.flowabbit.runtime.errors;

/**
 * Webhook signature verification failed (bad HMAC, skew, missing header).
 *
 * <p>This exception is <b>only</b> raised when the inbound
 * webhook cannot be authenticated — bad signature, timestamp out of skew, or
 * a missing required header. Duplicate-event detection raises
 * {@link FlowabbitWebhookDuplicateEventError} instead. The two are siblings,
 * NOT parent/child — callers cannot accidentally catch a duplicate event as
 * a signature error.
 */
public class FlowabbitWebhookSignatureError extends FlowabbitError {

    public FlowabbitWebhookSignatureError(String message) {
        super(message);
    }
}
