package com.flowabbit.runtime.errors;

import java.util.Map;

/**
 * Maps ({@code httpStatus}, parsed Problem Details body) to a typed
 * exception class.
 *
 * <p>5 HTTP status classes only. Callers should switch on
 * {@code getErrorCode()} rather than adding subclasses.
 */
public final class ErrorMapper {

    private ErrorMapper() {
    }

    public static FlowabbitApiError fromResponse(int httpStatus, Map<String, Object> body, Object rawResponse) {
        Map<String, Object> safe = body == null ? Map.of() : body;
        // Problem Details wire: code / detail / request_id. Legacy fields and
        // the OAuth token-endpoint fields (error, error_description) are not
        // read here; TokenManager has its own RFC 6749 adapter.
        String errorCode = nonEmptyString(safe.get("code"), "unknown_error");
        String message = stringOr(safe.get("detail"), "");
        String requestId = stringOr(safe.get("request_id"), "");

        if (httpStatus == 401 || httpStatus == 403) {
            return new FlowabbitAuthError(errorCode, message, requestId, httpStatus, rawResponse);
        }
        if (httpStatus == 429) {
            return new FlowabbitRateLimitError(errorCode, message, requestId, httpStatus, rawResponse);
        }
        if (httpStatus >= 400 && httpStatus < 500) {
            return new FlowabbitValidationError(errorCode, message, requestId, httpStatus, rawResponse);
        }
        if (httpStatus >= 500 && httpStatus < 600) {
            return new FlowabbitServerError(errorCode, message, requestId, httpStatus, rawResponse);
        }
        return new FlowabbitApiError(errorCode, message, requestId, httpStatus, rawResponse);
    }

    /** Only JSON strings count; numbers, objects and other values are never coerced. */
    private static String stringOr(Object value, String fallback) {
        return value instanceof String ? (String) value : fallback;
    }

    private static String nonEmptyString(Object value, String fallback) {
        String s = stringOr(value, "");
        return s.isEmpty() ? fallback : s;
    }
}
