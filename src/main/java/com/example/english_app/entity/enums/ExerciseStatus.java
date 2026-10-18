package com.example.english_app.entity.enums;

/** Life cycle of a skill exercise: only PUBLISHED ones reach students; a published one is replaced by a new version, never edited. */
public enum ExerciseStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED
}
