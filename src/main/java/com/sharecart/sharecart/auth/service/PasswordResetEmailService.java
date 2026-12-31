package com.sharecart.sharecart.auth.service;

public interface PasswordResetEmailService {

    void sendPasswordResetEmail(
            String toEmail,
            String recipientName,
            String resetLink,
            String resetCode
    );
}
