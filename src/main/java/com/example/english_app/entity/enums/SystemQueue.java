package com.example.english_app.entity.enums;

/** Background work the admin can watch: rows waiting, being processed, failed for good, or stuck. */
public enum SystemQueue {
    LEARNING_EVENTS,
    ROADMAP_GENERATION,
    NOTIFICATION_OUTBOX,
    ACCOUNT_DELETION,
    SPEAKING_JOBS,
    PRONUNCIATION_XP_RETRY
}
