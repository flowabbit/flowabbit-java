package com.flowabbit.runtime;

/** Production {@link Clock} — wraps {@code System.currentTimeMillis()} + {@code Thread.sleep}. */
public final class SystemClock implements Clock {

    @Override
    public double time() {
        return System.currentTimeMillis() / 1000.0;
    }

    @Override
    public void sleep(double seconds) {
        if (seconds <= 0) {
            return;
        }
        try {
            Thread.sleep((long) (seconds * 1000));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
