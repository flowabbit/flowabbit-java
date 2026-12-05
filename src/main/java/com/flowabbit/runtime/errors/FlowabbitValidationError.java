package com.flowabbit.runtime.errors;

/** 4xx other than 401/403/429 — request shape / validation failure. */
public class FlowabbitValidationError extends FlowabbitApiError {

    public FlowabbitValidationError(String errorCode, String message, String requestId, int httpStatus, Object rawResponse) {
        super(errorCode, message, requestId, httpStatus, rawResponse);
    }
}
