package com.flowabbit.runtime.errors;

/** 401 / 403 — authentication or authorization failure. */
public class FlowabbitAuthError extends FlowabbitApiError {

    public FlowabbitAuthError(String errorCode, String message, String requestId, int httpStatus, Object rawResponse) {
        super(errorCode, message, requestId, httpStatus, rawResponse);
    }
}
