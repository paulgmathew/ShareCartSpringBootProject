package com.sharecart.sharecart.auth.dto;

public record RegisterResponse(
        String message,
        String email,
        boolean emailVerified,
        String completionToken
) {
    public RegisterResponse(String message, String email, boolean emailVerified) {
        this(message, email, emailVerified, null);
    }
}
