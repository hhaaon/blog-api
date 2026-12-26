package com.hao.blog.user.api;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.nio.charset.StandardCharsets;

/**
 * At least 8 characters. At most 72 bytes, because BCrypt refuses more; accented
 * letters and emoji take several bytes each.
 */
@Constraint(validatedBy = NewPassword.Validator.class)
@Retention(RetentionPolicy.RUNTIME)
public @interface NewPassword {

    String message() default "must have 8 characters or more, up to 72 bytes";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<NewPassword, String> {

        @Override
        public boolean isValid(
                String password,
                ConstraintValidatorContext context
        ) {
            return password != null
                    && !password.isBlank()
                    && password.length() >= 8
                    && password.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }
}
