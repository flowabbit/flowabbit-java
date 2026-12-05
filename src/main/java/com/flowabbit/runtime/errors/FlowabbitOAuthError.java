package com.flowabbit.runtime.errors;

/** OAuth2 token endpoint failure (RFC 6749 §5.2 {@code OAuthTokenError} schema). */
public class FlowabbitOAuthError extends FlowabbitError {

    private final String error;
    private final String errorDescription;
    private final Integer httpStatus;
    private final Object rawResponse;

    public FlowabbitOAuthError(String error, String errorDescription, Integer httpStatus, Object rawResponse) {
        super(buildMessage(error, errorDescription));
        this.error = error;
        this.errorDescription = errorDescription;
        this.httpStatus = httpStatus;
        this.rawResponse = rawResponse;
    }

    private static String buildMessage(String error, String desc) {
        if (desc == null || desc.isEmpty()) {
            return "OAuth error: " + error;
        }
        return "OAuth error: " + error + " — " + desc;
    }

    public String getError() {
        return error;
    }

    public String getErrorDescription() {
        return errorDescription;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public Object getRawResponse() {
        return rawResponse;
    }
}
