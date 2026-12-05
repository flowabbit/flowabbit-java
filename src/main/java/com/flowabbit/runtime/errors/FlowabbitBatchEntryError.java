package com.flowabbit.runtime.errors;

/**
 * Batch entry-level error (OpenAPI {@code V1EntryError} schema).
 *
 * <p>NOT thrown — returned as a value inside batch result lists. Iterate
 * results and check {@code instanceof FlowabbitBatchEntryError}.
 *
 * <p>The "Batch" prefix distinguishes entry-level errors from per-request
 * errors; the PHP, Python and Go SDKs use the same name.
 */
public final class FlowabbitBatchEntryError {

    private final String errorCode;
    private final String apiMessage;
    private final String requestId;
    private final int index;

    public FlowabbitBatchEntryError(String errorCode, String message, String requestId, int index) {
        this.errorCode = errorCode;
        this.apiMessage = message;
        this.requestId = requestId == null ? "" : requestId;
        this.index = index;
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

    public int getIndex() {
        return index;
    }

    @Override
    public String toString() {
        return "FlowabbitBatchEntryError(index=" + index + ", error_code='" + errorCode + "')";
    }
}
