package com.example.english_app.service.ipa;

import java.time.LocalDate;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.ipa.FailedJob;
import com.example.english_app.event.PronunciationCompletedEvent;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.ipa.FailedJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class RetryableGamificationService {

    private final StudentStatRepository studentStatRepository;
    private final FailedJobRepository failedJobRepository;

    @Retryable(
            retryFor = { TransientDataAccessException.class, CannotAcquireLockException.class },
            maxAttempts = 3,
            backoff = @Backoff(delay = 1000, multiplier = 2)
    )
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void addXp(PronunciationCompletedEvent event) {
        if (event == null || event.getXpReward() <= 0) {
            return;
        }
        studentStatRepository.addXp(event.getStudentId(), event.getXpReward());
        studentStatRepository.recordActivityDay(event.getStudentId(), LocalDate.now(AppTimeZone.ZONE));
        log.info("XP added: studentId={}, +{}xp, logId={}",
                event.getStudentId(), event.getXpReward(), event.getLogId());
    }

    // Signature must match addXp parameters with leading Exception so Spring Retry resolves @Recover.
    @Recover
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recover(Exception ex, PronunciationCompletedEvent event) {
        log.error("[DLQ] Failed to add {} XP for studentId={} after 3 retries. logId={}. Error: {}",
                event.getXpReward(), event.getStudentId(), event.getLogId(), ex.getMessage());

        try {
            FailedJob failedJob = FailedJob.builder()
                    .studentId(event.getStudentId())
                    .payloadJson(buildPayloadJson(event))
                    .errorMessage(ex.getMessage())
                    .build();
            failedJobRepository.save(failedJob);
        } catch (Exception dlqEx) {
            log.error("[DLQ-CRITICAL] Could not save to failed_jobs for studentId={}. Manual intervention required!",
                    event.getStudentId(), dlqEx);
        }
    }

    private String buildPayloadJson(PronunciationCompletedEvent event) {
        return String.format(
                "{\"studentId\":%d,\"xpReward\":%d,\"logId\":%d}",
                event.getStudentId(), event.getXpReward(), event.getLogId()
        );
    }
}
