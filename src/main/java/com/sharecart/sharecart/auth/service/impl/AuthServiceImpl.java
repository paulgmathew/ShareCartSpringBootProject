package com.sharecart.sharecart.auth.service.impl;

import com.sharecart.sharecart.auth.dto.AuthResponse;
import com.sharecart.sharecart.auth.dto.LoginRequest;
import com.sharecart.sharecart.auth.dto.RegisterRequest;
import com.sharecart.sharecart.auth.dto.RegisterResponse;
import com.sharecart.sharecart.auth.dto.ResendVerificationRequest;
import com.sharecart.sharecart.auth.dto.VerifyEmailResponse;
import com.sharecart.sharecart.auth.dto.VerifyEmailCodeRequest;
import com.sharecart.sharecart.auth.service.AuthService;
import com.sharecart.sharecart.auth.service.VerificationEmailService;
import com.sharecart.sharecart.common.exception.InvalidCredentialsException;
import com.sharecart.sharecart.common.security.JwtUtil;
import com.sharecart.sharecart.user.model.User;
import com.sharecart.sharecart.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AuthServiceImpl implements AuthService {

    private static final int MAX_VERIFICATION_ATTEMPTS = 5;
    private static final int CODE_EXPIRY_MINUTES = 10;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final VerificationEmailService verificationEmailService;

    @Value("${app.mail.verify-base-url}")
    private String verifyBaseUrl;

    @Value("${app.mail.verification-expiry-minutes:30}")
    private long verificationExpiryMinutes;

    @Override
    public RegisterResponse register(RegisterRequest request) {
        if (userRepository.findByEmail(request.email()).isPresent()) {
            log.warn("Registration attempt with already-registered email");
            throw new IllegalStateException("Email is already registered: " + request.email());
        }

        String verificationToken = generateVerificationToken();
        String verificationCode = generateVerificationCode();
        LocalDateTime verificationExpiry = LocalDateTime.now().plusMinutes(verificationExpiryMinutes);

        User user = User.builder()
                .email(request.email())
                .passwordHash(passwordEncoder.encode(request.password()))
                .name(request.name())
                .emailVerified(false)
                .emailVerificationToken(verificationToken)
                .emailVerificationExpiresAt(verificationExpiry)
                .emailVerificationCodeHash(passwordEncoder.encode(verificationCode))
                .emailVerificationCodeExpiresAt(LocalDateTime.now().plusMinutes(CODE_EXPIRY_MINUTES))
                .emailVerificationAttempts(0)
                .emailVerificationSentAt(LocalDateTime.now())
                .build();

        User saved = userRepository.save(user);

        String verificationLink = buildVerificationLink(verificationToken);
        verificationEmailService.sendVerificationEmail(
                saved.getEmail(),
                saved.getName(),
                verificationLink,
                verificationCode
        );
        log.info("User registered and verification email queued userId={}", saved.getId());

        return new RegisterResponse(
                "Registration successful. Please check your email to verify your account.",
                saved.getEmail(),
                saved.isEmailVerified()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        // deliberately use a generic error to avoid revealing whether the email exists
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> {
                    log.warn("Login attempt with unknown email");
                    return new InvalidCredentialsException();
                });

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("Login failed — wrong password userId={}", user.getId());
            throw new InvalidCredentialsException();
        }

        if (!user.isEmailVerified()) {
            log.warn("Login blocked for unverified email userId={}", user.getId());
            throw new IllegalStateException("Email is not verified. Please verify your email before logging in.");
        }

        log.info("User logged in userId={}", user.getId());
        String token = jwtUtil.generateToken(user.getId(), user.getEmail());

        return new AuthResponse(token, "Bearer", user.getId(), user.getEmail(), user.getName());
    }

    @Override
    public VerifyEmailResponse verifyEmail(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Verification token is required");
        }

        User user = userRepository.findByEmailVerificationToken(token)
                .orElseThrow(() -> new IllegalArgumentException("Invalid verification token"));

        LocalDateTime expiry = user.getEmailVerificationExpiresAt();
        if (expiry == null || expiry.isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("Verification token has expired. Please request a new verification email.");
        }

        user.setEmailVerified(true);
        user.setEmailVerifiedAt(LocalDateTime.now());
        user.setEmailVerificationToken(null);
        user.setEmailVerificationExpiresAt(null);
        clearVerificationCode(user);

        User saved = userRepository.save(user);
        log.info("Email verified userId={}", saved.getId());

        return new VerifyEmailResponse(
                "Email verified successfully. You can now log in.",
                saved.getEmail(),
                saved.isEmailVerified()
        );
    }

    @Override
    public VerifyEmailResponse verifyEmailCode(VerifyEmailCodeRequest request) {
        User user = userRepository.findByEmail(request.email().trim())
                .orElseThrow(() -> new IllegalArgumentException("Invalid verification code"));

        if (user.isEmailVerified()) {
            return new VerifyEmailResponse(
                    "Email is already verified.",
                    user.getEmail(),
                    true
            );
        }

        if (user.getEmailVerificationAttempts() >= MAX_VERIFICATION_ATTEMPTS) {
            throw new IllegalStateException(
                    "Too many invalid attempts. Request a new verification email."
            );
        }

        if (user.getEmailVerificationCodeExpiresAt() == null
                || user.getEmailVerificationCodeExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException(
                    "Verification code has expired. Request a new verification email."
            );
        }

        if (user.getEmailVerificationCodeHash() == null
                || !passwordEncoder.matches(
                        request.code(),
                        user.getEmailVerificationCodeHash()
                )) {
            user.setEmailVerificationAttempts(
                    user.getEmailVerificationAttempts() + 1
            );
            userRepository.save(user);
            throw new IllegalArgumentException("Invalid verification code");
        }

        user.setEmailVerified(true);
        user.setEmailVerifiedAt(LocalDateTime.now());
        user.setEmailVerificationToken(null);
        user.setEmailVerificationExpiresAt(null);
        clearVerificationCode(user);
        User saved = userRepository.save(user);

        return new VerifyEmailResponse(
                "Email verified successfully. You can now log in.",
                saved.getEmail(),
                true
        );
    }

    @Override
    public VerifyEmailResponse resendVerificationEmail(ResendVerificationRequest request) {
        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new IllegalArgumentException("No account found for email: " + request.email()));

        if (user.isEmailVerified()) {
            return new VerifyEmailResponse(
                    "Email is already verified.",
                    user.getEmail(),
                    true
            );
        }

        if (user.getEmailVerificationSentAt() != null
                && user.getEmailVerificationSentAt()
                        .plusSeconds(RESEND_COOLDOWN_SECONDS)
                        .isAfter(LocalDateTime.now())) {
            throw new IllegalStateException(
                    "Please wait before requesting another verification email."
            );
        }

        String verificationToken = generateVerificationToken();
        String verificationCode = generateVerificationCode();
        LocalDateTime verificationExpiry = LocalDateTime.now().plusMinutes(verificationExpiryMinutes);

        user.setEmailVerificationToken(verificationToken);
        user.setEmailVerificationExpiresAt(verificationExpiry);
        user.setEmailVerificationCodeHash(passwordEncoder.encode(verificationCode));
        user.setEmailVerificationCodeExpiresAt(
                LocalDateTime.now().plusMinutes(CODE_EXPIRY_MINUTES)
        );
        user.setEmailVerificationAttempts(0);
        user.setEmailVerificationSentAt(LocalDateTime.now());

        User saved = userRepository.save(user);
        String verificationLink = buildVerificationLink(verificationToken);
        verificationEmailService.sendVerificationEmail(
                saved.getEmail(),
                saved.getName(),
                verificationLink,
                verificationCode
        );
        log.info("Verification email resent userId={}", saved.getId());

        return new VerifyEmailResponse(
                "Verification email sent. Please check your inbox.",
                saved.getEmail(),
                false
        );
    }

    private String generateVerificationToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private String generateVerificationCode() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    private void clearVerificationCode(User user) {
        user.setEmailVerificationCodeHash(null);
        user.setEmailVerificationCodeExpiresAt(null);
        user.setEmailVerificationAttempts(0);
    }

    private String buildVerificationLink(String token) {
        if (verifyBaseUrl.contains("{token}")) {
            return verifyBaseUrl.replace("{token}", token);
        }
        return verifyBaseUrl + token;
    }
}
