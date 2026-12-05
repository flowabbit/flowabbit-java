package com.flowabbit.runtime.errors;

/** 5xx — server-side failure. */
public class FlowabbitServerError extends FlowabbitApiError {

    public FlowabbitServerError(String errorCode, String message, String requestId, int httpStatus, Object rawResponse) {
        super(errorCode, message, requestId, httpStatus, rawResponse);
    }
}
