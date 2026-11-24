package com.example.english_app.entity.enums;

public enum LearningStatus {
    NEW,
    LEARNING,
    REVIEWING,
    MASTERED,
    /** Mastered, remembered for 90+ days and used correctly in context (adaptive v2 §2.7). */
    PROFICIENT
}
