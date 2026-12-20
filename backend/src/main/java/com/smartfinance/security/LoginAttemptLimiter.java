package com.smartfinance.security;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/** In-memory failed-login counter. Not shared between servers and reset on restart. */
public class LoginAttemptLimiter {

    private static final int CLEANUP_THRESHOLD = 10_000;

    private static final class State {
        int failures;
        long windowStart;
        long blockedUntil;
    }

    private final int maxFailures;
    private final long windowMillis;
    private final long lockMillis;
    private final LongSupplier clock;
    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(int maxFailures, long windowMillis, long lockMillis, LongSupplier clock) {
        this.maxFailures = maxFailures;
        this.windowMillis = windowMillis;
        this.lockMillis = lockMillis;
        this.clock = clock;
    }

    /** Seconds the caller must wait, or 0 when the key is not blocked. */
    public long retryAfterSeconds(String key) {
        State state = states.get(key);
        if (state == null) {
            return 0;
        }
        long remaining;
        synchronized (state) {
            remaining = state.blockedUntil - clock.getAsLong();
        }
        return remaining <= 0 ? 0 : (remaining + 999) / 1000;
    }

    public void recordFailure(String key) {
        if (states.size() > CLEANUP_THRESHOLD) {
            removeExpired();
        }
        long now = clock.getAsLong();
        State state = states.computeIfAbsent(key, k -> new State());
        synchronized (state) {
            if (state.failures == 0 || now - state.windowStart > windowMillis) {
                state.failures = 0;
                state.windowStart = now;
            }
            state.failures++;
            if (state.failures >= maxFailures) {
                state.blockedUntil = now + lockMillis;
                state.failures = 0;
            }
        }
    }

    public void recordSuccess(String key) {
        states.remove(key);
    }

    private void removeExpired() {
        long now = clock.getAsLong();
        states.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                return e.getValue().blockedUntil <= now && now - e.getValue().windowStart > windowMillis;
            }
        });
    }
}