package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.service.tutor.TutorJobs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** AI tutor upkeep; nothing runs while tutor.enabled or tutor.worker.enabled is off. */
@Slf4j
@Component
@RequiredArgsConstructor
public class TutorJob {

    private final TutorJobs jobs;

    @Scheduled(cron = "${tutor.reindex-cron:0 0 * * * *}", zone = AppTimeZone.ID)
    @SchedulerLock(name = "tutorKnowledgeJob", lockAtMostFor = "PT50M", lockAtLeastFor = "PT1M")
    public void refreshKnowledge() {
        jobs.refreshKnowledge();
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    @SchedulerLock(name = "tutorStaleAnswerJob", lockAtMostFor = "PT5M")
    public void failStaleAnswers() {
        if (!jobs.workerActive()) {
            return;
        }
        int failed = jobs.failStaleAnswers();
        if (failed > 0) {
            log.warn("Marked {} tutor answers FAILED after their instance stopped writing them", failed);
        }
    }

    @Scheduled(cron = "0 20 3 * * *", zone = AppTimeZone.ID)
    @SchedulerLock(name = "tutorAttachmentCleanupJob", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void deleteExpiredAttachments() {
        if (!jobs.workerActive()) {
            return;
        }
        int deleted = jobs.deleteExpiredAttachments();
        if (deleted > 0) {
            log.info("Deleted {} expired tutor attachments", deleted);
        }
    }
}
