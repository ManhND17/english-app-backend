package com.example.english_app.entity.enums;

/** Reasons a word must be reviewed on its own: a flagged word is never published by bulk approval. */
public enum VocabularyQualityFlag {
    AI_GENERATED,
    IPA_MISSING,
    IPA_HETERONYM,
    MEANING_MISSING,
    EXAMPLE_MISSING,
    TOPIC_UNCERTAIN,
    LEVEL_MISMATCH,
    POS_MISSING
}
