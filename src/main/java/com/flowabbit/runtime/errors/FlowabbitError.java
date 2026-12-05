package com.flowabbit.runtime.errors;

/**
 * Root of all Flowabbit SDK runtime exceptions.
 *
 * <p>Only 5 HTTP status classes (Validation / Auth / RateLimit / Server /
 * Network) plus OAuth, webhook signature, webhook duplicate, and batch
 * entry. Callers switch on {@code errorCode} rather than per-code
 * subclasses.
 */
public class FlowabbitError extends RuntimeException {

    public FlowabbitError(String message) {
        super(message);
    }

    public FlowabbitError(String message, Throwable cause) {
        super(message, cause);
    }
}
