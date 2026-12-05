package com.flowabbit.runtime;

/**
 * Pluggable clock — production uses {@link SystemClock}; tests inject a fake.
 */
public interface Clock {

    /** @return current epoch seconds (double precision). */
    double time();

    /** Sleep for the given seconds. {@code seconds <= 0} is a no-op. */
    void sleep(double seconds);
}
