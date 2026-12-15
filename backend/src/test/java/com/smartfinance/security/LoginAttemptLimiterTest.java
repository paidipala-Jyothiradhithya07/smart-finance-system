package com.smartfinance.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {

    private final AtomicLong now = new AtomicLong(1_000_000L);
    private final LoginAttemptLimiter limiter =
            new LoginAttemptLimiter(5, 15 * 60_000L, 15 * 60_000L, now::get);

    private void fail(String key, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(key);
        }
    }

    @Test
    void fourFailuresDoNotBlock() {
        fail("a", 4);
        assertThat(limiter.retryAfterSeconds("a")).isZero();
    }

    @Test
    void fifthFailureBlocks() {
        fail("a", 5);
        assertThat(limiter.retryAfterSeconds("a")).isEqualTo(900);
    }

    @Test
    void blockExpiresAfterTheLockTime() {
        fail("a", 5);
        now.addAndGet(15 * 60_000L + 1);
        assertThat(limiter.retryAfterSeconds("a")).isZero();
    }

    @Test
    void retryAfterCountsDown() {
        fail("a", 5);
        now.addAndGet(60_000L);
        assertThat(limiter.retryAfterSeconds("a")).isEqualTo(840);
    }

    @Test
    void successClearsTheCounter() {
        fail("a", 4);
        limiter.recordSuccess("a");
        fail("a", 4);
        assertThat(limiter.retryAfterSeconds("a")).isZero();
    }

    @Test
    void oldFailuresOutsideTheWindowDoNotCount() {
        fail("a", 4);
        now.addAndGet(15 * 60_000L + 1);
        fail("a", 4);
        assertThat(limiter.retryAfterSeconds("a")).isZero();
    }

    @Test
    void oneKeyDoesNotBlockAnother() {
        fail("a", 5);
        assertThat(limiter.retryAfterSeconds("b")).isZero();
    }

    @Test
    void counterRestartsAfterABlock() {
        fail("a", 5);
        now.addAndGet(15 * 60_000L + 1);
        fail("a", 4);
        assertThat(limiter.retryAfterSeconds("a")).isZero();
    }
}