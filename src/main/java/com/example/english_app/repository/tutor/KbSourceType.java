package com.example.english_app.repository.tutor;

public enum KbSourceType {
    GRAMMAR_POINT,
    EXERCISE_ITEM,
    VOCABULARY,
    MATERIAL,
    ATTACHMENT;

    public boolean isLibrary() {
        return this == GRAMMAR_POINT || this == EXERCISE_ITEM || this == VOCABULARY;
    }
}
