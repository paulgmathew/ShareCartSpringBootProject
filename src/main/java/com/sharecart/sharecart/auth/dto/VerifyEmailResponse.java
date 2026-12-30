package com.sharecart.sharecart.auth.dto;

public record VerifyEmailResponse(
        String message,
        String email,
        boolean emailVerified,
        String completionToken
) {
    public VerifyEmailResponse(String message, String email, boolean emailVerified) {
        this(message, email, emailVerified, null);
    }
}
