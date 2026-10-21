package com.example.english_app.entity.enums;

public enum ModuleType {
    PRONUNCIATION,
    VOCABULARY,
    SPEAKING,
    READING,
    LISTENING,
    GRAMMAR;

    /** Reading, listening and grammar assignments point at a skill exercise and are graded automatically. */
    public boolean isSkillExercise() {
        return this == READING || this == LISTENING || this == GRAMMAR;
    }
}
