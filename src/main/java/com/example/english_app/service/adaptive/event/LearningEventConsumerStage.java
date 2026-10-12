package com.example.english_app.service.adaptive.event;

public enum LearningEventConsumerStage {
    ROADMAP_PROGRESS,
    LEARNER_MODEL,
    STUDY_TIME,
    /** After the learner model and study time, so the day's snapshot holds the new values. */
    PROGRESS_SNAPSHOT,
    MILESTONE,
    PLAN_CACHE
}
