package com.sharecart.sharecart.auth.service;

import com.sharecart.sharecart.auth.repository.PasswordResetRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasswordResetCleanupService {

    private final PasswordResetRepository passwordResetRepository;

    @Scheduled(cron = "0 15 * * * *")
    @Transactional
    public void removeExpiredResets() {
        LocalDateTime now = LocalDateTime.now();
        passwordResetRepository
                .deleteByCodeExpiresAtBeforeAndCompletionTokenIsNull(
                        now.minusMinutes(15)
                );
        passwordResetRepository
                .deleteByCompletionTokenExpiresAtBefore(now);
    }
}
