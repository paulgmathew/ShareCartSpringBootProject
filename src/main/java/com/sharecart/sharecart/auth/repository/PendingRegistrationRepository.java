package com.sharecart.sharecart.auth.repository;

import com.sharecart.sharecart.auth.model.PendingRegistration;
import java.util.Optional;
import java.util.UUID;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PendingRegistrationRepository
        extends JpaRepository<PendingRegistration, UUID> {

    Optional<PendingRegistration> findByEmail(String email);

    Optional<PendingRegistration> findByVerificationToken(String token);

    Optional<PendingRegistration> findByCompletionToken(String token);

    long deleteByVerificationCodeExpiresAtBeforeAndEmailVerifiedFalse(
            LocalDateTime cutoff
    );

    long deleteByCompletionTokenExpiresAtBeforeAndEmailVerifiedTrue(
            LocalDateTime cutoff
    );
}
