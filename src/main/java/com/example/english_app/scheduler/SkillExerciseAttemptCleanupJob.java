package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.service.practice.SkillExerciseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Daily cleanup of skill exercise attempts started and never submitted. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkillExerciseAttemptCleanupJob {

    private final SkillExerciseService skillExerciseService;

    @Scheduled(cron = "${practice.cleanup-cron:0 30 3 * * *}", zone = AppTimeZone.ID)
    public void deleteAbandonedAttempts() {
        int deleted = skillExerciseService.deleteAbandonedAttempts();
        if (deleted > 0) {
            log.info("Deleted {} abandoned skill exercise attempts", deleted);
        }
    }
}
