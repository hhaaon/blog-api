package com.hao.blog.user.security;

import com.hao.blog.config.AuthProperties;
import com.hao.blog.user.application.TooManyAttemptsException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slows down password guessing. Every client address may fail a few times in a
 * time window. The counts live in memory, which is enough for one instance.
 *
 * <p>It limits addresses rather than accounts, because otherwise anyone who
 * knows the author's email could lock the author out.
 */
@Component
public class AttemptLimiter {

    private final Map<String, Attempts> attemptsByClient =
            new ConcurrentHashMap<>();

    private final AuthProperties properties;
    private final Clock clock;

    public AttemptLimiter(AuthProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** Counts first, so requests sent at the same time can't slip through. */
    public void acquire(String client) {
        Instant now = clock.instant();

        attemptsByClient.values()
                .removeIf(attempts -> !attempts.endsAt().isAfter(now));

        Attempts attempts = attemptsByClient.merge(
                client,
                new Attempts(1, now.plus(properties.attemptWindow())),
                (current, first) ->
                        new Attempts(current.count() + 1, current.endsAt())
        );

        if (attempts.count() > properties.maxAttempts()) {
            throw new TooManyAttemptsException(
                    Duration.between(now, attempts.endsAt())
            );
        }
    }

    /** Takes back an attempt that succeeded, so only failures count. */
    public void release(String client) {
        attemptsByClient.computeIfPresent(
                client,
                (key, current) -> current.count() == 1
                        ? null
                        : new Attempts(current.count() - 1, current.endsAt())
        );
    }

    private record Attempts(int count, Instant endsAt) {
    }
}
