package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.entity.user.User;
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

    public enum GenerationStage {
        LOAD_SOURCE,
        BUILD_SSML,
        SYNTHESIZE_TTS,
        VALIDATE_MP3,
        UPLOAD_MEDIA,
        VALIDATE_DURATION,
        ATTACH_METADATA
    }

    public AdminSkillExerciseResponse generate(Long exerciseId) {
        return generateFromSource(exerciseId, audioStore.loadSource(exerciseId));
    }

    public AdminSkillExerciseResponse generate(Long exerciseId, User actor) {
        return generateFromSource(exerciseId, audioStore.loadSource(exerciseId, actor));
    }

    private AdminSkillExerciseResponse generateFromSource(
            Long exerciseId,
            SkillExerciseAudioStore.AudioSource source) {
        GenerationStage stage = GenerationStage.BUILD_SSML;
        CloudinaryService.UploadedFile uploaded = null;
        try {
            String ssml = ssmlBuilder.build(source.transcript());

            stage = GenerationStage.SYNTHESIZE_TTS;
            byte[] mp3 = azureTtsService.synthesizeSsml(ssml);

            stage = GenerationStage.VALIDATE_MP3;
            requireValidMp3(mp3);

            stage = GenerationStage.UPLOAD_MEDIA;
            uploaded = cloudinaryService.uploadWithMetadataStaged(
                    mp3, "video", "skill-exercises/listening");

            stage = GenerationStage.VALIDATE_DURATION;
            short duration = requireSupportedDuration(uploaded.durationSeconds());

            stage = GenerationStage.ATTACH_METADATA;
            audioStore.attach(source.exerciseId(), source.transcript(), uploaded.url(), duration);
        } catch (AppException exception) {
            queueUploadedForDeletion(uploaded);
            if (exception.getErrorCode() == ErrorCode.EXERCISE_EDIT_CONFLICT
                    || exception.getErrorCode() == ErrorCode.EXERCISE_INVALID_CONTENT
                    || exception.getErrorCode() == ErrorCode.EXERCISE_NOT_EDITABLE
                    || exception.getErrorCode() == ErrorCode.EXERCISE_NOT_FOUND) {
                throw exception;
            }
            log.error("Listening audio generation failed at stage [{}] for exercise {}: errorCode={}",
                    stage, exerciseId, exception.getErrorCode(), exception);
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        } catch (RuntimeException exception) {
            queueUploadedForDeletion(uploaded);
            log.error("Listening audio generation failed at stage [{}] for exercise {}: {}",
                    stage, exerciseId, exception.getMessage(), exception);
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        }
        activateAttachedUpload(uploaded);
        // Read after attach; a response failure must not queue an audio file that the DB now references.
        return adminService.get(exerciseId);
    }

    private static void requireValidMp3(byte[] audio) {
        if (audio == null || audio.length < MIN_MP3_BYTES) {
            log.warn("Synthesized audio is empty or too small: bytes={}", audio == null ? 0 : audio.length);
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        }
        String mime = AudioMetricsService.detectMime(audio);
        if (!"audio/mpeg".equals(mime)) {
            log.warn("Synthesized audio has invalid MIME type: actual='{}', expected='audio/mpeg'", mime);
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        }
    }

    private static short requireSupportedDuration(Double durationSeconds) {
        if (durationSeconds == null || !Double.isFinite(durationSeconds) || durationSeconds <= 0) {
            log.warn("Listening audio duration is missing or non-positive: durationSeconds={}", durationSeconds);
            throw ErrorCode.LISTENING_AUDIO_FAILED.toException();
        }
        long roundedUp = (long) Math.ceil(durationSeconds);
        if (roundedUp < 30 || roundedUp > 120) {
            log.warn("Listening audio duration {}s is outside allowed range [30, 120]s (measured={})",
                    roundedUp, durationSeconds);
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
