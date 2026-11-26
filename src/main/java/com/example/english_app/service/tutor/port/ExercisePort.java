package com.example.english_app.service.tutor.port;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/** A student's skill exercise attempts, read so the tutor can explain a result without giving away an answer. */
public interface ExercisePort {

    /** One item of a submitted attempt, as the student saw it on the result screen. */
    record ResultItem(long exerciseId, String exerciseTitle, String grammarName, String question, String answer,
            String correctAnswer, boolean correct, String explanation) {
    }

    /** Empty unless the attempt is the student's own, is submitted, and contains the item. */
    Optional<ResultItem> submittedItem(long studentId, long attemptId, long itemId);

    /** Of {@code exerciseIds}, those the student has submitted at least once. */
    Set<Long> submittedExercises(long studentId, Collection<Long> exerciseIds);
}
