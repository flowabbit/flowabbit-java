package com.flowabbit;

import com.flowabbit.http.HttpResponse;
import com.flowabbit.runtime.RateLimitInfo;

/**
 * Wrapper exposing parsed JSON {@code data} and rate-limit info on a response.
 *
 * <p>{@code data} is the <b>untyped</b> parsed JSON body — a
 * {@link java.util.Map} (object), a {@link java.util.List} (array), or
 * {@code null} (204 / empty body).
 */
public final class ApiResponse {

    private final Object data;
    private final RateLimitInfo rateLimit;
    private final String requestId;
    private final int httpStatus;
    private final HttpResponse raw;

    public ApiResponse(Object data, RateLimitInfo rateLimit, String requestId, int httpStatus, HttpResponse raw) {
        this.data = data;
        this.rateLimit = rateLimit;
        this.requestId = requestId == null ? "" : requestId;
        this.httpStatus = httpStatus;
        this.raw = raw;
    }

    /** @return parsed JSON body — {@code Map}, {@code List}, or {@code null}. */
    public Object getData() {
        return data;
    }

    public RateLimitInfo getRateLimit() {
        return rateLimit;
    }

    public String getRequestId() {
        return requestId;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public HttpResponse getRaw() {
        return raw;
    }
}
