package com.sharecart.sharecart.auth.dto;

public record PasswordResetResponse(
        String message,
        String resetToken
) {
}
