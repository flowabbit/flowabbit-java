package com.flowabbit.runtime.errors;

/** 429 — rate limit exceeded. */
public class FlowabbitRateLimitError extends FlowabbitApiError {

    public FlowabbitRateLimitError(String errorCode, String message, String requestId, int httpStatus, Object rawResponse) {
        super(errorCode, message, requestId, httpStatus, rawResponse);
    }
}
