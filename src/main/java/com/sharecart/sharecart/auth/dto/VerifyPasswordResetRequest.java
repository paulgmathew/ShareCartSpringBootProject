package com.sharecart.sharecart.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record VerifyPasswordResetRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email")
        String email,
        @NotBlank(message = "Reset code is required")
        @Pattern(regexp = "\\d{6}", message = "Reset code must be 6 digits")
        String code
) {
}
