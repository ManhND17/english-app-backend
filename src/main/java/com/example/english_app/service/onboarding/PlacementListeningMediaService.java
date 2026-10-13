package com.example.english_app.service.onboarding;

import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.question.Question;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.question.QuestionRepository;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.storage.AzureBlobStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pre-generates immutable listening media; placement requests never synthesize TTS on demand. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlacementListeningMediaService {

    private final QuestionRepository questionRepository;
    private final AzureTtsService ttsService;
    private final AzureBlobStorageService blobStorageService;
    private final PlacementQuestionQualityValidator qualityValidator;

    public Map<String, Object> generateMissingAudio() {
        List<Question> questions = questionRepository.findBySkillAndQuestionType(
                Skill.LISTENING, QuestionType.LISTENING);

        int generated = 0;
        int skipped = 0;
        int activated = 0;
        int deactivatedInvalid = 0;
        Map<Long, String> failures = new LinkedHashMap<>();

        for (Question question : questions) {
            boolean approvedPendingAudio = qualityValidator.isApprovedPendingAudio(question);
            if (!Boolean.TRUE.equals(question.getIsActive()) && !approvedPendingAudio) {
                continue;
            }

            final PlacementQuestionQualityValidator.ListeningPrompt prompt;
            try {
                prompt = qualityValidator.validateListeningContent(question);
            } catch (AppException exception) {
                failures.put(question.getId(), exception.getMessage());
                if (Boolean.TRUE.equals(question.getIsActive())) {
                    question.setIsActive(false);
                    questionRepository.save(question);
                    deactivatedInvalid++;
                }
                log.warn("Deactivated invalid placement listening question {}: {}",
                        question.getId(), exception.getMessage());
                continue;
            }

            try {
                if (qualityValidator.isTrustedAudioUrl(question.getPlacementAudioUrl())) {
                    if (approvedPendingAudio && !Boolean.TRUE.equals(question.getIsActive())) {
                        qualityValidator.markMediaPublished(question);
                        question.setIsActive(true);
                        questionRepository.save(question);
                        activated++;
                    }
                    skipped++;
                    continue;
                }

                byte[] audio = ttsService.synthesizeWord(prompt.transcript(), prompt.voice());
                if (audio == null || audio.length < 512) {
                    throw new IllegalStateException("Azure TTS returned an empty or truncated MP3");
                }
                String blobPath = "audio/placement/" + question.getCefrLevel().name().toLowerCase(Locale.ROOT)
                        + "/q_" + question.getId() + ".mp3";
                String url = blobStorageService.uploadAudio(blobPath, audio, "audio/mpeg");
                if (!qualityValidator.isTrustedAudioUrl(url)) {
                    throw new IllegalStateException("Blob storage returned an unsafe placement audio URL");
                }

                question.setPlacementAudioUrl(url);
                if (approvedPendingAudio && !Boolean.TRUE.equals(question.getIsActive())) {
                    qualityValidator.markMediaPublished(question);
                    question.setIsActive(true);
                    activated++;
                }
                questionRepository.save(question);
                generated++;
            } catch (Exception exception) {
                String reason = exception.getMessage() != null
                        ? exception.getMessage()
                        : exception.getClass().getSimpleName();
                failures.put(question.getId(), reason);
                log.error("Failed to generate placement listening audio for question {}",
                        question.getId(), exception);
            }
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("total", generated + skipped + failures.size());
        report.put("generated", generated);
        report.put("skipped", skipped);
        report.put("activated", activated);
        report.put("deactivatedInvalid", deactivatedInvalid);
        report.put("failed", failures.size());
        report.put("failures", failures);
        return report;
    }
}
