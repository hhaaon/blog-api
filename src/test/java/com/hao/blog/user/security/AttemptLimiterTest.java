package com.hao.blog.user.security;

import com.hao.blog.config.AuthProperties;
import com.hao.blog.user.application.TooManyAttemptsException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AttemptLimiterTest {

    private static final String CLIENT = "203.0.113.7";

    private final MovableClock clock = new MovableClock();

    private final AttemptLimiter limiter = new AttemptLimiter(
            new AuthProperties(true, 3, Duration.ofMinutes(15)),
            clock
    );

    @Test
    void afterTheLastAllowedFailure_clientMustWaitForTheWindowToEnd() {
        fail(CLIENT, 3);
        clock.move(Duration.ofMinutes(5));

        TooManyAttemptsException exception = assertThrows(
                TooManyAttemptsException.class,
                () -> limiter.acquire(CLIENT)
        );
        assertThat(exception.retryAfter()).isEqualTo(Duration.ofMinutes(10));

        clock.move(Duration.ofMinutes(10));

        assertThatCode(() -> limiter.acquire(CLIENT))
                .doesNotThrowAnyException();
    }

    @Test
    void successes_neverUseUpTheLimit() {
        for (int i = 0; i < 20; i++) {
            limiter.acquire(CLIENT);
            limiter.release(CLIENT);
        }

        assertThatCode(() -> fail(CLIENT, 3)).doesNotThrowAnyException();
    }

    @Test
    void aSuccess_doesNotForgiveEarlierFailures() {
        fail(CLIENT, 2);
        limiter.acquire(CLIENT);
        limiter.release(CLIENT);
        fail(CLIENT, 1);

        assertThrows(
                TooManyAttemptsException.class,
                () -> limiter.acquire(CLIENT)
        );
    }

    @Test
    void oneClient_doesNotLockOutAnother() {
        fail(CLIENT, 3);

        assertThatCode(() -> limiter.acquire("198.51.100.4"))
                .doesNotThrowAnyException();
    }

    @Test
    void attemptsAtTheSameTime_cannotSlipThrough() {
        AtomicInteger allowed = new AtomicInteger();

        IntStream.range(0, 200).parallel().forEach(i -> {
            try {
                limiter.acquire(CLIENT);
                allowed.incrementAndGet();
            } catch (TooManyAttemptsException ignored) {
                // Expected for all but three.
            }
        });

        assertThat(allowed).hasValue(3);
    }

    private void fail(String client, int times) {
        for (int i = 0; i < times; i++) {
            limiter.acquire(client);
        }
    }

    private static class MovableClock extends Clock {

        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void move(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
