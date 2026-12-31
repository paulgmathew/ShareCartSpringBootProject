package com.sharecart.sharecart.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sharecart.sharecart.auth.dto.AuthResponse;
import com.sharecart.sharecart.auth.dto.LoginRequest;
import com.sharecart.sharecart.auth.dto.RegisterRequest;
import com.sharecart.sharecart.auth.dto.StartRegistrationRequest;
import com.sharecart.sharecart.auth.dto.RegisterResponse;
import com.sharecart.sharecart.auth.dto.ResendVerificationRequest;
import com.sharecart.sharecart.auth.dto.VerifyEmailResponse;
import com.sharecart.sharecart.auth.dto.VerifyEmailCodeRequest;
import com.sharecart.sharecart.auth.dto.CompleteRegistrationRequest;
import com.sharecart.sharecart.auth.dto.ForgotPasswordRequest;
import com.sharecart.sharecart.auth.dto.VerifyPasswordResetRequest;
import com.sharecart.sharecart.auth.dto.ResetPasswordRequest;
import com.sharecart.sharecart.auth.model.PasswordReset;
import com.sharecart.sharecart.auth.service.VerificationEmailService;
import com.sharecart.sharecart.common.exception.InvalidCredentialsException;
import com.sharecart.sharecart.common.security.JwtUtil;
import com.sharecart.sharecart.user.model.User;
import com.sharecart.sharecart.user.repository.UserRepository;
import com.sharecart.sharecart.auth.model.PendingRegistration;
import com.sharecart.sharecart.auth.repository.PendingRegistrationRepository;
import com.sharecart.sharecart.auth.repository.PasswordResetRepository;
import com.sharecart.sharecart.auth.service.PasswordResetEmailService;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PendingRegistrationRepository pendingRegistrationRepository;

    @Mock
    private PasswordResetRepository passwordResetRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private VerificationEmailService verificationEmailService;

    @Mock
    private PasswordResetEmailService passwordResetEmailService;

    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(
                userRepository,
                pendingRegistrationRepository,
                passwordResetRepository,
                passwordEncoder,
                jwtUtil,
                verificationEmailService,
                passwordResetEmailService
        );
        ReflectionTestUtils.setField(authService, "verifyBaseUrl", "http://localhost:8080/api/v1/auth/verify-email?token=");
        ReflectionTestUtils.setField(authService, "verificationExpiryMinutes", 30L);
    }

    @Test
    void shouldRegisterUnverifiedUserAndSendVerificationEmail() {
        StartRegistrationRequest request =
                new StartRegistrationRequest("paul@example.com", "Paul");
        when(userRepository.findByEmail(request.email())).thenReturn(Optional.empty());
        when(pendingRegistrationRepository.findByEmail(request.email()))
                .thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-code");
        when(pendingRegistrationRepository.save(any(PendingRegistration.class)))
                .thenAnswer(invocation -> {
            PendingRegistration pending = invocation.getArgument(0);
            pending.setId(UUID.randomUUID());
            return pending;
        });

        RegisterResponse response = authService.register(request);

        assertEquals("paul@example.com", response.email());
        assertFalse(response.emailVerified());
        verify(jwtUtil, never()).generateToken(any(UUID.class), anyString());

        ArgumentCaptor<PendingRegistration> registrationCaptor =
                ArgumentCaptor.forClass(PendingRegistration.class);
        verify(pendingRegistrationRepository).save(registrationCaptor.capture());
        PendingRegistration saved = registrationCaptor.getValue();
        assertFalse(saved.isEmailVerified());
        assertNotNull(saved.getVerificationToken());
        assertNotNull(saved.getVerificationTokenExpiresAt());
        assertNotNull(saved.getVerificationCodeHash());
        verify(userRepository, never()).save(any(User.class));

        verify(verificationEmailService).sendVerificationEmail(
                anyString(),
                anyString(),
                anyString(),
                anyString()
        );
    }

    @Test
    void shouldBlockLoginWhenEmailNotVerified() {
        LoginRequest request = new LoginRequest("paul@example.com", "password123");
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("paul@example.com")
                .passwordHash("encoded-password")
                .emailVerified(false)
                .build();

        when(userRepository.findByEmail(request.email())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.password(), user.getPasswordHash())).thenReturn(true);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> authService.login(request));

        assertTrue(ex.getMessage().contains("Email is not verified"));
        verify(jwtUtil, never()).generateToken(any(UUID.class), anyString());
    }

    @Test
    void shouldLoginWhenEmailVerified() {
        LoginRequest request = new LoginRequest("paul@example.com", "password123");
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("paul@example.com")
                .name("Paul")
                .passwordHash("encoded-password")
                .emailVerified(true)
                .build();

        when(userRepository.findByEmail(request.email())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.password(), user.getPasswordHash())).thenReturn(true);
        when(jwtUtil.generateToken(user.getId(), user.getEmail())).thenReturn("jwt-token");

        AuthResponse response = authService.login(request);

        assertEquals("jwt-token", response.token());
        assertEquals(user.getId(), response.userId());
        assertEquals("paul@example.com", response.email());
    }

    @Test
    void shouldVerifyEmailWithValidToken() {
        String token = "valid-token";
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("paul@example.com")
                .emailVerified(false)
                .emailVerificationToken(token)
                .emailVerificationExpiresAt(LocalDateTime.now().plusMinutes(5))
                .build();

        when(userRepository.findByEmailVerificationToken(token)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VerifyEmailResponse response = authService.verifyEmail(token);

        assertTrue(response.emailVerified());
        assertEquals("paul@example.com", response.email());
        assertTrue(user.isEmailVerified());
        assertNull(user.getEmailVerificationToken());
        assertNull(user.getEmailVerificationExpiresAt());
        assertNotNull(user.getEmailVerifiedAt());
    }

    @Test
    void shouldRejectExpiredVerificationToken() {
        String token = "expired-token";
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("paul@example.com")
                .emailVerified(false)
                .emailVerificationToken(token)
                .emailVerificationExpiresAt(LocalDateTime.now().minusMinutes(1))
                .build();

        when(userRepository.findByEmailVerificationToken(token)).thenReturn(Optional.of(user));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> authService.verifyEmail(token));
        assertTrue(ex.getMessage().contains("expired"));
    }

    @Test
    void shouldResendVerificationEmailForUnverifiedUser() {
        ResendVerificationRequest request = new ResendVerificationRequest("paul@example.com");
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("paul@example.com")
                .name("Paul")
                .emailVerified(false)
                .build();

        when(userRepository.findByEmail(request.email())).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VerifyEmailResponse response = authService.resendVerificationEmail(request);

        assertFalse(response.emailVerified());
        assertNotNull(user.getEmailVerificationToken());
        assertNotNull(user.getEmailVerificationExpiresAt());
        verify(verificationEmailService).sendVerificationEmail(
                anyString(),
                anyString(),
                anyString(),
                anyString()
        );
    }

    @Test
    void shouldRejectInvalidCredentials() {
        LoginRequest request = new LoginRequest("paul@example.com", "password123");
        when(userRepository.findByEmail(request.email())).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class, () -> authService.login(request));
    }

    @Test
    void shouldVerifyEmailWithSixDigitCode() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("paul@example.com")
                .emailVerified(false)
                .emailVerificationCodeHash("hashed-code")
                .emailVerificationCodeExpiresAt(LocalDateTime.now().plusMinutes(5))
                .emailVerificationAttempts(0)
                .build();

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("483921", "hashed-code")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(
                invocation -> invocation.getArgument(0)
        );

        VerifyEmailResponse response = authService.verifyEmailCode(
                new VerifyEmailCodeRequest("paul@example.com", "483921")
        );

        assertTrue(response.emailVerified());
        assertTrue(user.isEmailVerified());
        assertNull(user.getEmailVerificationCodeHash());
        assertEquals(0, user.getEmailVerificationAttempts());
    }

    @Test
    void shouldCountInvalidVerificationCodeAttempts() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("paul@example.com")
                .emailVerified(false)
                .emailVerificationCodeHash("hashed-code")
                .emailVerificationCodeExpiresAt(LocalDateTime.now().plusMinutes(5))
                .emailVerificationAttempts(4)
                .build();

        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("000000", "hashed-code")).thenReturn(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> authService.verifyEmailCode(
                        new VerifyEmailCodeRequest("paul@example.com", "000000")
                )
        );
        assertEquals(5, user.getEmailVerificationAttempts());
        verify(userRepository).save(user);
    }

    @Test
    void shouldCreateUserOnlyAfterPendingRegistrationIsVerified() {
        PendingRegistration pending = PendingRegistration.builder()
                .id(UUID.randomUUID())
                .email("paul@example.com")
                .name("Paul")
                .verificationToken("token")
                .verificationTokenExpiresAt(LocalDateTime.now().plusMinutes(5))
                .verificationCodeHash("hash")
                .verificationCodeExpiresAt(LocalDateTime.now().plusMinutes(5))
                .lastSentAt(LocalDateTime.now().minusMinutes(2))
                .emailVerified(true)
                .completionToken("completion-token")
                .completionTokenExpiresAt(LocalDateTime.now().plusMinutes(5))
                .build();

        when(pendingRegistrationRepository.findByCompletionToken("completion-token"))
                .thenReturn(Optional.of(pending));
        when(userRepository.findByEmail(pending.getEmail()))
                .thenReturn(Optional.empty());
        when(passwordEncoder.encode("password123")).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(UUID.randomUUID());
            return user;
        });
        when(jwtUtil.generateToken(any(UUID.class), anyString()))
                .thenReturn("jwt-token");

        AuthResponse response = authService.completeRegistration(
                new CompleteRegistrationRequest(
                        "completion-token",
                        "password123"
                )
        );

        assertEquals("jwt-token", response.token());
        assertEquals(pending.getEmail(), response.email());
        assertTrue(response.userId() != null);
        verify(pendingRegistrationRepository).delete(pending);
    }

    @Test
    void shouldVerifyResetCodeAndUpdatePassword() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("paul@example.com")
                .passwordHash("old-hash")
                .emailVerified(true)
                .build();
        PasswordReset reset = PasswordReset.builder()
                .id(UUID.randomUUID())
                .email(user.getEmail())
                .resetToken("reset-link-token")
                .resetTokenExpiresAt(LocalDateTime.now().plusMinutes(20))
                .codeHash("hashed-code")
                .codeExpiresAt(LocalDateTime.now().plusMinutes(5))
                .attempts(0)
                .sentAt(LocalDateTime.now().minusMinutes(2))
                .build();

        when(passwordResetRepository.findByEmail(user.getEmail()))
                .thenReturn(Optional.of(reset));
        when(passwordEncoder.matches("483921", "hashed-code")).thenReturn(true);
        when(passwordResetRepository.save(any(PasswordReset.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        var verification = authService.verifyPasswordReset(
                new VerifyPasswordResetRequest(user.getEmail(), "483921")
        );
        assertNotNull(verification.resetToken());

        when(passwordResetRepository.findByCompletionToken(verification.resetToken()))
                .thenReturn(Optional.of(reset));
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("NewPassword123")).thenReturn("new-hash");

        authService.resetPassword(
                new ResetPasswordRequest(verification.resetToken(), "NewPassword123")
        );

        assertEquals("new-hash", user.getPasswordHash());
        verify(passwordResetRepository).delete(reset);
    }
}
