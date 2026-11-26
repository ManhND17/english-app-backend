package com.example.english_app.entity.enums;

/** What a plan limit counts; the same key appears in a limit error's data and in GET /me/ai-usage features. */
public enum LimitType {
    /** AI requests per day shared by speaking practice, scenario suggestions and pronunciation practice. */
    AI_DAILY,
    /** AI tutor questions per day. */
    TUTOR_DAILY,
    /** Speaking scenarios the learner created. */
    CUSTOM_SCENARIO,
    /** Learner turns in one session of a learner-created scenario. */
    SESSION_TURNS,
    /** A feature only a higher plan has, e.g. chat needs PRO_MAX. */
    FEATURE_PLAN,
    /** A course requiring a higher plan. */
    COURSE_PLAN
}
