package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.practice.SkillExerciseItemRepository;
import com.example.english_app.repository.practice.SkillExerciseRepository;
import com.example.english_app.service.storage.StoredFileStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SkillExerciseAudioStore {

    private final SkillExerciseRepository exerciseRepository;
    private final SkillExerciseItemRepository itemRepository;
    private final ExerciseContentValidator contentValidator;
    private final StoredFileStore storedFileStore;
    private final SkillExerciseEditorAccess editorAccess;

    /** Validates the complete draft before any paid provider call is made. */
    @Transactional(readOnly = true)
    public AudioSource loadSource(Long exerciseId) {
        SkillExercise exercise = exerciseRepository.findDetailedById(exerciseId)
                .orElseThrow(() -> ErrorCode.EXERCISE_NOT_FOUND.toException());
        editorAccess.requireCanModify(exercise);
        requireEditableListeningDraft(exercise);
        List<SkillExerciseItem> items = itemRepository.findAllByExerciseIdOrderByPositionAsc(exerciseId);
        ExerciseContentValidationResponse validation = contentValidator.validate(
                exercise, items, ExerciseContentValidator.Phase.DRAFT);
        if (!validation.valid()) {
            throw ErrorCode.EXERCISE_INVALID_CONTENT.toException(validation);
        }
        return new AudioSource(exercise.getId(), exercise.getTranscript());
    }

    /** Rechecks the transcript under a row lock so stale audio can never be attached after an edit. */
    @Transactional
    public void attach(
            Long exerciseId,
            String expectedTranscript,
            String audioUrl,
            short durationSeconds) {
        SkillExercise exercise = exerciseRepository.findByIdForUpdate(exerciseId)
                .orElseThrow(() -> ErrorCode.EXERCISE_NOT_FOUND.toException());
        requireEditableListeningDraft(exercise);
        if (!Objects.equals(expectedTranscript, exercise.getTranscript())) {
            throw ErrorCode.EXERCISE_EDIT_CONFLICT.toException();
        }
        if (audioUrl == null || audioUrl.isBlank() || durationSeconds < 30 || durationSeconds > 120) {
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        }

        String previousUrl = exercise.getAudioUrl();
        exercise.setAudioUrl(audioUrl);
        exercise.setAudioDurationSeconds(durationSeconds);
        exerciseRepository.saveAndFlush(exercise);
        if (previousUrl != null && !previousUrl.isBlank() && !previousUrl.equals(audioUrl)) {
            storedFileStore.queueDeletionByUrl(previousUrl);
        }
    }

    private static void requireEditableListeningDraft(SkillExercise exercise) {
        if (exercise.getStatus() != ExerciseStatus.DRAFT || exercise.getSkill() != PracticeSkill.LISTENING) {
            throw ErrorCode.EXERCISE_NOT_EDITABLE.toException();
        }
    }

    public record AudioSource(Long exerciseId, String transcript) {
    }
}
