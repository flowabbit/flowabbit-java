package com.flowabbit.runtime.errors;

/** connect / read timeout / DNS / TCP reset — no HTTP response received. */
public class FlowabbitNetworkError extends FlowabbitError {

    public FlowabbitNetworkError(String message) {
        super(message);
    }

    public FlowabbitNetworkError(String message, Throwable cause) {
        super(message, cause);
    }
}
