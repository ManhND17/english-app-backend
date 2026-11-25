package com.example.english_app.event;

/** A course material was created, got a new file, was renamed or deleted; the AI tutor re-reads it after commit. */
public record TeachingMaterialChangedEvent(Long materialId, Change change) {

    public enum Change {
        CREATED,
        FILE_REPLACED,
        RENAMED,
        DELETED
    }
}
