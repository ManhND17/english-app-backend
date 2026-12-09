package com.example.english_app.entity.enums;

/** INVALID rows failed validation and are never retried; FAILED rows failed on a provider call and can be retried. */
public enum VocabularyImportItemStatus {
    PENDING,
    CREATED,
    SKIPPED,
    FAILED,
    INVALID
}
