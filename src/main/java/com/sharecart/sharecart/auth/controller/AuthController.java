package com.sharecart.sharecart.auth.controller;

import com.sharecart.sharecart.auth.dto.AuthResponse;
import com.sharecart.sharecart.auth.dto.LoginRequest;
import com.sharecart.sharecart.auth.dto.RegisterResponse;
import com.sharecart.sharecart.auth.dto.StartRegistrationRequest;
import com.sharecart.sharecart.auth.dto.CompleteRegistrationRequest;
import com.sharecart.sharecart.auth.dto.ResendVerificationRequest;
import com.sharecart.sharecart.auth.dto.VerifyEmailResponse;
import com.sharecart.sharecart.auth.dto.VerifyEmailCodeRequest;
import com.sharecart.sharecart.auth.dto.ForgotPasswordRequest;
import com.sharecart.sharecart.auth.dto.VerifyPasswordResetRequest;
import com.sharecart.sharecart.auth.dto.ResetPasswordRequest;
import com.sharecart.sharecart.auth.dto.PasswordResetResponse;
import com.sharecart.sharecart.auth.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    // POST /api/v1/auth/register
    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(
            @Valid @RequestBody StartRegistrationRequest request) {
        log.info("POST /api/v1/auth/register");
        RegisterResponse response = authService.register(request);
        log.info("Registration successful email={}", response.email());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/register/complete")
    public ResponseEntity<AuthResponse> completeRegistration(
            @Valid @RequestBody CompleteRegistrationRequest request) {
        log.info("POST /api/v1/auth/register/complete");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.completeRegistration(request));
    }

    // POST /api/v1/auth/login
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        log.info("POST /api/v1/auth/login");
        AuthResponse response = authService.login(request);
        log.info("Login successful userId={}", response.userId());
        return ResponseEntity.ok(response);
    }

    // GET /api/v1/auth/verify-email?token=...
    @GetMapping("/verify-email")
    public ResponseEntity<VerifyEmailResponse> verifyEmail(@RequestParam("token") String token) {
        log.info("GET /api/v1/auth/verify-email");
        VerifyEmailResponse response = authService.verifyEmail(token);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/verify-email")
    public ResponseEntity<VerifyEmailResponse> verifyEmailCode(
            @Valid @RequestBody VerifyEmailCodeRequest request) {
        log.info("POST /api/v1/auth/verify-email");
        return ResponseEntity.ok(authService.verifyEmailCode(request));
    }

    // POST /api/v1/auth/resend-verification
    @PostMapping("/resend-verification")
    public ResponseEntity<VerifyEmailResponse> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request) {
        log.info("POST /api/v1/auth/resend-verification");
        VerifyEmailResponse response = authService.resendVerificationEmail(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<PasswordResetResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(authService.requestPasswordReset(request));
    }

    @PostMapping("/verify-reset-code")
    public ResponseEntity<PasswordResetResponse> verifyResetCode(
            @Valid @RequestBody VerifyPasswordResetRequest request) {
        return ResponseEntity.ok(authService.verifyPasswordReset(request));
    }

    @GetMapping("/reset-password")
    public ResponseEntity<PasswordResetResponse> verifyResetToken(
            @RequestParam("token") String token) {
        return ResponseEntity.ok(authService.verifyPasswordResetToken(token));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<PasswordResetResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(authService.resetPassword(request));
    }
}
