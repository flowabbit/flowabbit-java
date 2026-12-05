package com.flowabbit;

import com.flowabbit.runtime.Clock;

import java.util.ArrayList;
import java.util.List;

/** Deterministic clock for tests. Mirrors the Python SDK's FakeClock. */
public final class FakeClock implements Clock {

    public double now;
    public final List<Double> sleeps = new ArrayList<>();

    public FakeClock() {
        this(1_700_000_000.0);
    }

    public FakeClock(double now) {
        this.now = now;
    }

    @Override
    public double time() {
        return now;
    }

    @Override
    public void sleep(double seconds) {
        sleeps.add(seconds);
        now += seconds;
    }

    public void advance(double seconds) {
        now += seconds;
    }
}
