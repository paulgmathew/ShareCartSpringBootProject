package com.sharecart.sharecart.auth.repository;

import com.sharecart.sharecart.auth.model.PasswordReset;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PasswordResetRepository extends JpaRepository<PasswordReset, UUID> {

    Optional<PasswordReset> findByEmail(String email);

    Optional<PasswordReset> findByResetToken(String resetToken);

    Optional<PasswordReset> findByCompletionToken(String completionToken);

    long deleteByCodeExpiresAtBeforeAndCompletionTokenIsNull(LocalDateTime cutoff);

    long deleteByCompletionTokenExpiresAtBefore(LocalDateTime cutoff);
}
