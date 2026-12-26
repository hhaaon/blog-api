package com.hao.blog.user.api;

import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NewPassword String newPassword
) {
}
