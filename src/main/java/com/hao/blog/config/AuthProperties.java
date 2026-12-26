package com.hao.blog.config;

import jakarta.validation.constraints.Min;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * @param registrationEnabled whether visitors can create accounts
 * @param maxAttempts         failed sign-ins or registrations allowed per
 *                            client address within the window
 */
@Validated
@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        @DefaultValue("true")
        boolean registrationEnabled,

        @DefaultValue("10")
        @Min(1)
        int maxAttempts,

        @DefaultValue("15m")
        @DurationMin(nanos = 0, inclusive = false)
        Duration attemptWindow
) {
}
