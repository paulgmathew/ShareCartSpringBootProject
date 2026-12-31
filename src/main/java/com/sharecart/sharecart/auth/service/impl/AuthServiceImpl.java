package com.sharecart.sharecart.auth.service.impl;

import com.sharecart.sharecart.auth.dto.AuthResponse;
import com.sharecart.sharecart.auth.dto.LoginRequest;
import com.sharecart.sharecart.auth.dto.StartRegistrationRequest;
import com.sharecart.sharecart.auth.dto.CompleteRegistrationRequest;
import com.sharecart.sharecart.auth.dto.RegisterResponse;
import com.sharecart.sharecart.auth.dto.ResendVerificationRequest;
import com.sharecart.sharecart.auth.dto.VerifyEmailResponse;
import com.sharecart.sharecart.auth.dto.VerifyEmailCodeRequest;
import com.sharecart.sharecart.auth.dto.ForgotPasswordRequest;
import com.sharecart.sharecart.auth.dto.VerifyPasswordResetRequest;
import com.sharecart.sharecart.auth.dto.ResetPasswordRequest;
import com.sharecart.sharecart.auth.dto.PasswordResetResponse;
import com.sharecart.sharecart.auth.service.AuthService;
import com.sharecart.sharecart.auth.service.VerificationEmailService;
import com.sharecart.sharecart.auth.model.PendingRegistration;
import com.sharecart.sharecart.auth.repository.PendingRegistrationRepository;
import com.sharecart.sharecart.auth.repository.PasswordResetRepository;
import com.sharecart.sharecart.auth.model.PasswordReset;
import com.sharecart.sharecart.auth.service.PasswordResetEmailService;
import com.sharecart.sharecart.common.exception.InvalidCredentialsException;
import com.sharecart.sharecart.common.security.JwtUtil;
import com.sharecart.sharecart.user.model.User;
import com.sharecart.sharecart.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.UUID;
import com.sharecart.sharecart.common.exception.ResourceNotFoundException;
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
    private final PendingRegistrationRepository pendingRegistrationRepository;
    private final PasswordResetRepository passwordResetRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final VerificationEmailService verificationEmailService;
    private final PasswordResetEmailService passwordResetEmailService;

    @Value("${app.mail.verify-base-url}")
    private String verifyBaseUrl;

    @Value("${app.mail.verification-expiry-minutes:30}")
    private long verificationExpiryMinutes;

    @Value("${app.mail.reset-base-url:sharecart://reset-password?token=}")
    private String resetBaseUrl;

    @Override
    public RegisterResponse register(StartRegistrationRequest request) {
        String email = request.email().trim().toLowerCase();
        var existingUser = userRepository.findByEmail(email);
        if (existingUser.isPresent()) {
            User user = existingUser.get();
            if (user.isEmailVerified()) {
                log.warn("Registration attempt with verified email");
                throw new IllegalStateException("Email is already registered: " + email);
            }
            VerifyEmailResponse resend = resendExistingUserVerification(user);
            return new RegisterResponse(
                    resend.message(),
                    resend.email(),
                    false,
                    null
            );
        }

        String verificationToken = generateVerificationToken();
        String verificationCode = generateVerificationCode();
        LocalDateTime now = LocalDateTime.now();
        PendingRegistration pending = pendingRegistrationRepository.findByEmail(email)
                .orElse(PendingRegistration.builder().email(email).build());

        if (pending.getLastSentAt() != null
                && pending.getLastSentAt().plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(now)) {
            throw new IllegalStateException(
                    "Please wait before requesting another verification email."
            );
        }

        pending.setName(request.name());
        pending.setVerificationToken(verificationToken);
        pending.setVerificationTokenExpiresAt(
                now.plusMinutes(verificationExpiryMinutes)
        );
        pending.setVerificationCodeHash(passwordEncoder.encode(verificationCode));
        pending.setVerificationCodeExpiresAt(now.plusMinutes(CODE_EXPIRY_MINUTES));
        pending.setVerificationAttempts(0);
        pending.setLastSentAt(now);
        pending.setCompletionToken(null);
        pending.setCompletionTokenExpiresAt(null);
        pending.setEmailVerified(false);
        PendingRegistration saved = pendingRegistrationRepository.save(pending);

        String verificationLink = buildVerificationLink(verificationToken);
        verificationEmailService.sendVerificationEmail(
                saved.getEmail(),
                saved.getName(),
                verificationLink,
                verificationCode
        );
        log.info("Registration verification queued registrationId={}", saved.getId());

        return new RegisterResponse(
                "Check your email to verify your account.",
                saved.getEmail(),
                false,
                null
        );
    }

    @Override
    public AuthResponse completeRegistration(CompleteRegistrationRequest request) {
        PendingRegistration pending = pendingRegistrationRepository
                .findByCompletionToken(request.completionToken())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid or expired registration session"
                ));

        if (!pending.isEmailVerified()
                || pending.getCompletionTokenExpiresAt() == null
                || pending.getCompletionTokenExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException(
                    "Verify your email again before setting a password."
            );
        }

        String email = pending.getEmail();
        if (userRepository.findByEmail(email).isPresent()) {
            throw new IllegalStateException("Email is already registered: " + email);
        }

        User user = User.builder()
                .email(email)
                .name(pending.getName())
                .passwordHash(passwordEncoder.encode(request.password()))
                .emailVerified(true)
                .emailVerifiedAt(LocalDateTime.now())
                .build();
        User saved = userRepository.save(user);
        pendingRegistrationRepository.delete(pending);

        String token = jwtUtil.generateToken(saved.getId(), saved.getEmail());
        return new AuthResponse(token, "Bearer", saved.getId(), saved.getEmail(), saved.getName());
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
    public PasswordResetResponse requestPasswordReset(
            ForgotPasswordRequest request
    ) {
        String email = request.email().trim().toLowerCase();
        User user = userRepository.findByEmail(email).orElse(null);
        if (user != null && user.isEmailVerified()) {
            PasswordReset reset = passwordResetRepository.findByEmail(email)
                    .orElse(PasswordReset.builder().email(email).build());
            LocalDateTime now = LocalDateTime.now();
            if (reset.getSentAt() != null
                    && reset.getSentAt().plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(now)) {
                return new PasswordResetResponse(
                        "If an account exists, password reset instructions have been sent.",
                        null
                );
            }

            String token = generateVerificationToken();
            String code = generateVerificationCode();
            reset.setResetToken(token);
            reset.setResetTokenExpiresAt(
                    now.plusMinutes(verificationExpiryMinutes)
            );
            reset.setCodeHash(passwordEncoder.encode(code));
            reset.setCodeExpiresAt(now.plusMinutes(CODE_EXPIRY_MINUTES));
            reset.setAttempts(0);
            reset.setSentAt(now);
            reset.setCompletionToken(null);
            reset.setCompletionTokenExpiresAt(null);
            passwordResetRepository.save(reset);
            passwordResetEmailService.sendPasswordResetEmail(
                    email,
                    user.getName(),
                    buildResetLink(token),
                    code
            );
        }

        return new PasswordResetResponse(
                "If an account exists, password reset instructions have been sent.",
                null
        );
    }

    @Override
    public PasswordResetResponse verifyPasswordReset(
            VerifyPasswordResetRequest request
    ) {
        PasswordReset reset = passwordResetRepository
                .findByEmail(request.email().trim().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid password reset code"
                ));
        if (reset.getAttempts() >= MAX_VERIFICATION_ATTEMPTS) {
            throw new IllegalStateException(
                    "Too many invalid attempts. Request a new reset email."
            );
        }
        if (reset.getCodeExpiresAt().isBefore(LocalDateTime.now())
                || !passwordEncoder.matches(request.code(), reset.getCodeHash())) {
            reset.setAttempts(reset.getAttempts() + 1);
            passwordResetRepository.save(reset);
            throw new IllegalArgumentException("Invalid or expired reset code");
        }
        return issueResetCompletionToken(reset);
    }

    @Override
    public PasswordResetResponse verifyPasswordResetToken(String token) {
        PasswordReset reset = passwordResetRepository.findByResetToken(token)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid password reset link"
                ));
        if (reset.getResetTokenExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException(
                    "Password reset link has expired. Request a new one."
            );
        }
        return issueResetCompletionToken(reset);
    }

    @Override
    public PasswordResetResponse resetPassword(ResetPasswordRequest request) {
        PasswordReset reset = passwordResetRepository
                .findByCompletionToken(request.resetToken())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Invalid or expired password reset session"
                ));
        if (reset.getCompletionTokenExpiresAt() == null
                || reset.getCompletionTokenExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException(
                    "Password reset session has expired."
            );
        }
        User user = userRepository.findByEmail(reset.getEmail())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found"
                ));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        userRepository.save(user);
        passwordResetRepository.delete(reset);
        return new PasswordResetResponse(
                "Password reset successfully. You can now log in.",
                null
        );
    }

    @Override
    public VerifyEmailResponse verifyEmail(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Verification token is required");
        }

        PendingRegistration pending = pendingRegistrationRepository
                .findByVerificationToken(token)
                .orElse(null);
        if (pending != null) {
            if (pending.getVerificationTokenExpiresAt().isBefore(LocalDateTime.now())) {
                throw new IllegalStateException(
                        "Verification token has expired. Please request a new verification email."
                );
            }
            return completePendingVerification(pending);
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
        PendingRegistration pending = pendingRegistrationRepository
                .findByEmail(request.email().trim().toLowerCase())
                .orElse(null);
        if (pending != null) {
            return verifyPendingCode(pending, request.code());
        }

        User user = userRepository.findByEmail(request.email().trim().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("Invalid verification code"));

        if (user.isEmailVerified()) {
            return new VerifyEmailResponse(
                    "Email is already verified.",
                    user.getEmail(),
                    true
            );
        }

        int attempts =
                user.getEmailVerificationAttempts() == null
                        ? 0
                        : user.getEmailVerificationAttempts();
        if (attempts >= MAX_VERIFICATION_ATTEMPTS) {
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
            user.setEmailVerificationAttempts(attempts + 1);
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
        String email = request.email().trim().toLowerCase();
        PendingRegistration pending = pendingRegistrationRepository.findByEmail(email)
                .orElse(null);
        if (pending != null) {
            return resendPendingVerification(pending);
        }

        User user = userRepository.findByEmail(email)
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

    private VerifyEmailResponse resendExistingUserVerification(User user) {
        LocalDateTime now = LocalDateTime.now();
        if (user.getEmailVerificationSentAt() != null
                && user.getEmailVerificationSentAt()
                        .plusSeconds(RESEND_COOLDOWN_SECONDS)
                        .isAfter(now)) {
            throw new IllegalStateException(
                    "A verification email was recently sent. Check your inbox or wait before retrying."
            );
        }

        String verificationToken = generateVerificationToken();
        String verificationCode = generateVerificationCode();
        user.setEmailVerificationToken(verificationToken);
        user.setEmailVerificationExpiresAt(
                now.plusMinutes(verificationExpiryMinutes)
        );
        user.setEmailVerificationCodeHash(passwordEncoder.encode(verificationCode));
        user.setEmailVerificationCodeExpiresAt(
                now.plusMinutes(CODE_EXPIRY_MINUTES)
        );
        user.setEmailVerificationAttempts(0);
        user.setEmailVerificationSentAt(now);
        User saved = userRepository.save(user);
        verificationEmailService.sendVerificationEmail(
                saved.getEmail(),
                saved.getName(),
                buildVerificationLink(verificationToken),
                verificationCode
        );
        return new VerifyEmailResponse(
                "Verification email resent. Please check your inbox.",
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

    private PasswordResetResponse issueResetCompletionToken(
            PasswordReset reset
    ) {
        String token = generateVerificationToken();
        reset.setCompletionToken(token);
        reset.setCompletionTokenExpiresAt(
                LocalDateTime.now().plusMinutes(CODE_EXPIRY_MINUTES)
        );
        reset.setAttempts(0);
        passwordResetRepository.save(reset);
        return new PasswordResetResponse(
                "Reset request verified. Create your new password.",
                token
        );
    }

    private String buildResetLink(String token) {
        if (resetBaseUrl.contains("{token}")) {
            return resetBaseUrl.replace("{token}", token);
        }
        return resetBaseUrl + token;
    }

    private VerifyEmailResponse verifyPendingCode(
            PendingRegistration pending,
            String code
    ) {
        if (pending.isEmailVerified()) {
            return new VerifyEmailResponse(
                    "Email is already verified. Set your password to finish.",
                    pending.getEmail(),
                    true,
                    pending.getCompletionToken()
            );
        }
        if (pending.getVerificationAttempts() >= MAX_VERIFICATION_ATTEMPTS) {
            throw new IllegalStateException(
                    "Too many invalid attempts. Request a new verification email."
            );
        }
        if (pending.getVerificationCodeExpiresAt().isBefore(LocalDateTime.now())
                || !passwordEncoder.matches(code, pending.getVerificationCodeHash())) {
            pending.setVerificationAttempts(pending.getVerificationAttempts() + 1);
            pendingRegistrationRepository.save(pending);
            throw new IllegalArgumentException("Invalid or expired verification code");
        }
        return completePendingVerification(pending);
    }

    private VerifyEmailResponse completePendingVerification(
            PendingRegistration pending
    ) {
        String completionToken = generateVerificationToken();
        pending.setEmailVerified(true);
        pending.setCompletionToken(completionToken);
        pending.setCompletionTokenExpiresAt(
                LocalDateTime.now().plusMinutes(CODE_EXPIRY_MINUTES)
        );
        pending.setVerificationAttempts(0);
        pendingRegistrationRepository.save(pending);
        return new VerifyEmailResponse(
                "Email verified. Set your password to finish creating the account.",
                pending.getEmail(),
                true,
                completionToken
        );
    }

    private VerifyEmailResponse resendPendingVerification(
            PendingRegistration pending
    ) {
        LocalDateTime now = LocalDateTime.now();
        if (pending.getLastSentAt().plusSeconds(RESEND_COOLDOWN_SECONDS).isAfter(now)) {
            throw new IllegalStateException(
                    "Please wait before requesting another verification email."
            );
        }

        String verificationToken = generateVerificationToken();
        String verificationCode = generateVerificationCode();
        pending.setEmailVerified(false);
        pending.setVerificationToken(verificationToken);
        pending.setVerificationTokenExpiresAt(
                now.plusMinutes(verificationExpiryMinutes)
        );
        pending.setVerificationCodeHash(passwordEncoder.encode(verificationCode));
        pending.setVerificationCodeExpiresAt(now.plusMinutes(CODE_EXPIRY_MINUTES));
        pending.setVerificationAttempts(0);
        pending.setLastSentAt(now);
        pending.setCompletionToken(null);
        pending.setCompletionTokenExpiresAt(null);
        PendingRegistration saved = pendingRegistrationRepository.save(pending);
        verificationEmailService.sendVerificationEmail(
                saved.getEmail(),
                saved.getName(),
                buildVerificationLink(verificationToken),
                verificationCode
        );
        return new VerifyEmailResponse(
                "Verification email sent. Please check your inbox.",
                saved.getEmail(),
                false,
                null
        );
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
