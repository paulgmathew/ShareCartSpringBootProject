package com.sharecart.sharecart.auth.service;

import com.sharecart.sharecart.auth.repository.PendingRegistrationRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PendingRegistrationCleanupService {

    private final PendingRegistrationRepository pendingRegistrationRepository;

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void removeExpiredPendingRegistrations() {
        long removed =
                pendingRegistrationRepository
                        .deleteByVerificationCodeExpiresAtBeforeAndEmailVerifiedFalse(
                                LocalDateTime.now().minusMinutes(15)
                        );
        removed +=
                pendingRegistrationRepository
                        .deleteByCompletionTokenExpiresAtBeforeAndEmailVerifiedTrue(
                                LocalDateTime.now()
                        );
        if (removed > 0) {
            log.info("Removed expired pending registrations count={}", removed);
        }
    }
}
