package com.sharecart.sharecart.auth.service;

import com.sharecart.sharecart.auth.dto.AuthResponse;
import com.sharecart.sharecart.auth.dto.LoginRequest;
import com.sharecart.sharecart.auth.dto.RegisterRequest;
import com.sharecart.sharecart.auth.dto.RegisterResponse;
import com.sharecart.sharecart.auth.dto.ResendVerificationRequest;
import com.sharecart.sharecart.auth.dto.StartRegistrationRequest;
import com.sharecart.sharecart.auth.dto.CompleteRegistrationRequest;
import com.sharecart.sharecart.auth.dto.VerifyEmailResponse;
import com.sharecart.sharecart.auth.dto.VerifyEmailCodeRequest;

public interface AuthService {

    RegisterResponse register(StartRegistrationRequest request);

    AuthResponse completeRegistration(CompleteRegistrationRequest request);

    AuthResponse login(LoginRequest request);

    VerifyEmailResponse verifyEmail(String token);

    VerifyEmailResponse verifyEmailCode(VerifyEmailCodeRequest request);

    VerifyEmailResponse resendVerificationEmail(ResendVerificationRequest request);
}
