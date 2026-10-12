package com.example.english_app.scheduler;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.repository.adaptive.LearnerProgressSnapshotRepository;
import com.example.english_app.service.adaptive.progress.ProgressSnapshotWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Writes the snapshot of yesterday for students who studied but have none (an event that failed or is still
 * queued). Safe on several instances: the writer overwrites one row per student and day.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProgressSnapshotReconcileJob {

    private final LearnerProgressSnapshotRepository snapshotRepository;
    private final ProgressSnapshotWriter writer;

    @Scheduled(cron = "${adaptive.progress.reconcile-cron:0 15 0 * * *}", zone = AppTimeZone.ID)
    public void reconcileYesterday() {
        reconcile(LocalDate.now(AppTimeZone.ZONE).minusDays(1));
    }

    int reconcile(LocalDate date) {
        int written = 0;
        for (Long studentId : snapshotRepository.findStudentsMissingSnapshot(date)) {
            try {
                writer.write(studentId, date);
                written++;
            } catch (RuntimeException e) {
                log.warn("Progress snapshot for student {} on {} failed: {}", studentId, date, e.getMessage());
            }
        }
        if (written > 0) log.info("Wrote {} missing progress snapshots for {}", written, date);
        return written;
    }
}
