package com.example.english_app.entity.enums;

public enum RecommendationReasonCode {
    SRS_DUE,
    ROADMAP_NEXT,
    WEAK_PHONEME,
    WEAK_SKILL,
    GOAL_FOCUS,
    ASSIGNMENT_OVERDUE,
    ASSIGNMENT_DUE,
    COURSE_SYLLABUS,
    /** A skill that is neither weak nor a goal, kept in practice so it does not fade. */
    SKILL_REFRESH,
    KEEP_STREAK
}
