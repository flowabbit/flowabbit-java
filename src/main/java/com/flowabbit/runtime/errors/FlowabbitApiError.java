package com.flowabbit.runtime.errors;

/**
 * Business endpoint error ({@code CustomerErrorResponse} envelope).
 *
 * <p>5 HTTP status-class subclasses. Callers should switch on
 * {@link #getErrorCode()} (see the error directory in the API documentation)
 * rather than adding a subclass per code.
 */
public class FlowabbitApiError extends FlowabbitError {

    private final String errorCode;
    private final String apiMessage;
    private final String requestId;
    private final int httpStatus;
    private final Object rawResponse;

    public FlowabbitApiError(String errorCode, String message, String requestId, int httpStatus, Object rawResponse) {
        super("[" + httpStatus + " " + errorCode + "] " + message);
        this.errorCode = errorCode;
        this.apiMessage = message;
        this.requestId = requestId;
        this.httpStatus = httpStatus;
        this.rawResponse = rawResponse;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getApiMessage() {
        return apiMessage;
    }

    public String getRequestId() {
        return requestId;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public Object getRawResponse() {
        return rawResponse;
    }
}
