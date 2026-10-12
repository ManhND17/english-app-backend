package com.example.english_app.scheduler;

import com.example.english_app.repository.adaptive.LearnerProgressSnapshotRepository;
import com.example.english_app.service.adaptive.progress.ProgressSnapshotWriter;

import java.time.LocalDate;

/** Test access to the package-private reconcile step of {@link ProgressSnapshotReconcileJob}. */
public final class ProgressSnapshotReconcileJobAccess {
    private ProgressSnapshotReconcileJobAccess() {
    }

    public static int reconcile(LearnerProgressSnapshotRepository snapshots, ProgressSnapshotWriter writer,
            LocalDate date) {
        return new ProgressSnapshotReconcileJob(snapshots, writer).reconcile(date);
    }
}
