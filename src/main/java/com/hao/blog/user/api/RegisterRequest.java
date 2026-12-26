package com.hao.blog.user.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank
        @Size(max = 254)
        // Not @Email, which refuses the spaces that registration trims away.
        @Pattern(
                regexp = "\\s*[^\\s@]+@[^\\s@]+\\s*",
                message = "must be an email address"
        )
        String email,

        @NewPassword
        String password
) {
}
