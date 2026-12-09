package com.example.english_app.service.demo;

import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.service.demo.DemoSeedStore.PendingEvent;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Rows of simulated practice, collected in memory and written in a few batches. */
final class DemoRows {

    record Attempt(long id, long exerciseId, long studentId, int attemptNo, LocalDateTime startedAt,
                   LocalDateTime submittedAt, int durationSeconds, int correct, int total, int score,
                   boolean repeatWithin24h) {
    }

    record Answer(long attemptId, long itemId, String answer, boolean correct) {
    }

    record PronunciationLog(long id, long studentId, long exampleWordId, int overall, int fluency, int completeness,
                            boolean stressCorrect, LocalDateTime practicedAt) {
    }

    record SpeakingSession(long id, long studentId, int scenarioId, LocalDateTime startedAt, LocalDateTime endedAt,
                           String evaluationJson, int taskCompletion, int hintsUsed, int xp, String snapshotJson) {
    }

    record SpeakingTurn(long id, long sessionId, int index, String speaker, String text, LocalDateTime at,
                        Double durationSeconds) {
    }

    record Day(LocalDate day, int xp, int measuredSeconds, int estimatedSeconds, int activities, LocalDateTime at) {
    }

    record Milestone(long studentId, String type, String key, LocalDateTime at, String payload) {
    }

    final List<Attempt> attempts = new ArrayList<>();
    final List<Answer> answers = new ArrayList<>();
    final List<PronunciationLog> pronunciationLogs = new ArrayList<>();
    final List<SpeakingSession> speakingSessions = new ArrayList<>();
    final List<SpeakingTurn> speakingTurns = new ArrayList<>();
    final List<PendingEvent> events = new ArrayList<>();
    final List<Day> days = new ArrayList<>();
    final List<Milestone> milestones = new ArrayList<>();
    final List<StudentVocabularyProgress> progress = new ArrayList<>();

    boolean isEmpty() {
        return attempts.isEmpty() && pronunciationLogs.isEmpty() && speakingSessions.isEmpty() && events.isEmpty()
                && days.isEmpty() && milestones.isEmpty() && progress.isEmpty();
    }

    void clear() {
        attempts.clear();
        answers.clear();
        pronunciationLogs.clear();
        speakingSessions.clear();
        speakingTurns.clear();
        events.clear();
        days.clear();
        milestones.clear();
        progress.clear();
    }
}
