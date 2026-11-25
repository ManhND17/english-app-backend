package com.example.english_app.service.tutor;

/** Gemini failed, blocked the content or timed out; reported to the client as TUTOR_AI_UNAVAILABLE. */
public class TutorAiException extends RuntimeException {

    public TutorAiException(String message) {
        super(message);
    }

    public TutorAiException(String message, Throwable cause) {
        super(message, cause);
    }
}
