package com.example.english_app.entity.enums;

/** A word's status in a word list; computed when read, never stored (docs/classroom/minigame_assignment/minigame_assignment_business.md). */
public enum WordStatus {
    NOT_STARTED,
    IN_PROGRESS,
    COMPLETED,
    /** Assignment lists only: the word was completed, but only before the assignment was given. */
    REPLAY_NEEDED
}
