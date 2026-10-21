package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.speaking.AudioMetricsService;
import com.example.english_app.service.storage.StoredFileStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class ListeningAudioService {

    private static final int MIN_MP3_BYTES = 512;

    private final SkillExerciseAudioStore audioStore;
    private final ListeningSsmlBuilder ssmlBuilder;
    private final AzureTtsService azureTtsService;
    private final CloudinaryService cloudinaryService;
    private final StoredFileStore storedFileStore;
    private final SkillExerciseAdminService adminService;

    public AdminSkillExerciseResponse generate(Long exerciseId) {
        SkillExerciseAudioStore.AudioSource source = audioStore.loadSource(exerciseId);
        CloudinaryService.UploadedFile uploaded = null;
        try {
            String ssml = ssmlBuilder.build(source.transcript());
            byte[] mp3 = azureTtsService.synthesizeSsml(ssml);
            requireValidMp3(mp3);

            uploaded = cloudinaryService.uploadWithMetadataStaged(
                    mp3, "video", "skill-exercises/listening");
            short duration = requireSupportedDuration(uploaded.durationSeconds());
            audioStore.attach(source.exerciseId(), source.transcript(), uploaded.url(), duration);
        } catch (AppException exception) {
            queueUploadedForDeletion(uploaded);
            if (exception.getErrorCode() == ErrorCode.EXERCISE_EDIT_CONFLICT
                    || exception.getErrorCode() == ErrorCode.EXERCISE_INVALID_CONTENT
                    || exception.getErrorCode() == ErrorCode.EXERCISE_NOT_EDITABLE
                    || exception.getErrorCode() == ErrorCode.EXERCISE_NOT_FOUND) {
                throw exception;
            }
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        } catch (RuntimeException exception) {
            queueUploadedForDeletion(uploaded);
            log.error("Listening audio generation failed for exercise {}: {}",
                    exerciseId, exception.getClass().getSimpleName());
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        }
        activateAttachedUpload(uploaded);
        // Read after attach; a response failure must not queue an audio file that the DB now references.
        return adminService.get(exerciseId);
    }

    private static void requireValidMp3(byte[] audio) {
        if (audio == null || audio.length < MIN_MP3_BYTES
                || !"audio/mpeg".equals(AudioMetricsService.detectMime(audio))) {
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        }
    }

    private static short requireSupportedDuration(Double durationSeconds) {
        if (durationSeconds == null || !Double.isFinite(durationSeconds) || durationSeconds <= 0) {
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        }
        long roundedUp = (long) Math.ceil(durationSeconds);
        if (roundedUp < 30 || roundedUp > 120) {
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        }
        return (short) roundedUp;
    }

    private void queueUploadedForDeletion(CloudinaryService.UploadedFile uploaded) {
        if (uploaded == null || uploaded.url() == null || uploaded.url().isBlank()) {
            return;
        }
        try {
            storedFileStore.queueDeletionByUrl(uploaded.url());
        } catch (RuntimeException cleanupFailure) {
            log.error("Could not queue unused listening audio for cleanup: publicId={}", uploaded.publicId());
        }
    }

    private void activateAttachedUpload(CloudinaryService.UploadedFile uploaded) {
        if (uploaded.storageRecordId() == null) {
            return;
        }
        try {
            storedFileStore.activate(uploaded.storageRecordId());
        } catch (RuntimeException activationFailure) {
            // The DB already references the URL. Stale-PENDING reconciliation will activate it later.
            log.warn("Listening audio attached but activation was deferred: publicId={}", uploaded.publicId());
        }
    }
}
