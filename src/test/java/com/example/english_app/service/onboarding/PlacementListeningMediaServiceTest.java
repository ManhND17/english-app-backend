package com.example.english_app.service.onboarding;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.question.Question;
import com.example.english_app.repository.question.QuestionRepository;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.storage.AzureBlobStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlacementListeningMediaServiceTest {

    @Mock private QuestionRepository questionRepository;
    @Mock private AzureTtsService ttsService;
    @Mock private AzureBlobStorageService blobStorageService;
    @Mock private PlacementQuestionQualityValidator qualityValidator;
    @InjectMocks private PlacementListeningMediaService service;

    @Test
    void generatesLongLivedAudioFromInternalTranscript() {
        Question question = Question.builder()
                .id(42L)
                .cefrLevel(CefrLevel.A2)
                .skill(Skill.LISTENING)
                .questionType(QuestionType.LISTENING)
                .contentJson("{\"transcript\":\"Welcome to the station. The next train leaves at ten fifteen.\","
                        + "\"question\":\"When does the train leave?\","
                        + "\"options\":[\"At 9:15\",\"At 9:50\",\"At 10:15\",\"At 10:50\"]}")
                .correctAnswer("At 10:15")
                .isActive(true)
                .build();
        byte[] mp3 = new byte[1024];
        when(questionRepository.findBySkillAndQuestionType(Skill.LISTENING, QuestionType.LISTENING))
                .thenReturn(List.of(question));
        when(qualityValidator.isApprovedPendingAudio(question)).thenReturn(false);
        when(qualityValidator.validateListeningContent(question)).thenReturn(
                new PlacementQuestionQualityValidator.ListeningPrompt(
                        "Welcome to the station. The next train leaves at ten fifteen.",
                        AzureTtsService.VOICE_FEMALE_US));
        when(qualityValidator.isTrustedAudioUrl(null)).thenReturn(false);
        when(ttsService.synthesizeWord(
                "Welcome to the station. The next train leaves at ten fifteen.",
                AzureTtsService.VOICE_FEMALE_US))
                .thenReturn(mp3);
        when(blobStorageService.uploadAudio(anyString(), org.mockito.ArgumentMatchers.same(mp3),
                org.mockito.ArgumentMatchers.eq("audio/mpeg")))
                .thenReturn("https://nexlingo.blob.core.windows.net/audio/opaque.mp3");
        when(qualityValidator.isTrustedAudioUrl(
                "https://nexlingo.blob.core.windows.net/audio/opaque.mp3")).thenReturn(true);

        Map<String, Object> report = service.generateMissingAudio();

        assertThat(report.get("generated")).isEqualTo(1);
        assertThat(question.getPlacementAudioUrl())
                .isEqualTo("https://nexlingo.blob.core.windows.net/audio/opaque.mp3");
        verify(questionRepository).save(question);
    }

    @Test
    void activatesReviewedStagedItemOnlyAfterBlobUploadSucceeds() {
        Question question = Question.builder()
                .id(84L)
                .cefrLevel(CefrLevel.B1)
                .skill(Skill.LISTENING)
                .questionType(QuestionType.LISTENING)
                .contentJson("{\"publicationStatus\":\"APPROVED_PENDING_AUDIO\"}")
                .correctAnswer("A safety inspection")
                .isActive(false)
                .build();
        byte[] mp3 = new byte[1024];
        String transcript = "Passengers should wait while the crew completes a final safety inspection.";
        String blobUrl = "https://nexlingo.blob.core.windows.net/audio/b1-q84.mp3";
        when(questionRepository.findBySkillAndQuestionType(Skill.LISTENING, QuestionType.LISTENING))
                .thenReturn(List.of(question));
        when(qualityValidator.isApprovedPendingAudio(question)).thenReturn(true);
        when(qualityValidator.validateListeningContent(question)).thenReturn(
                new PlacementQuestionQualityValidator.ListeningPrompt(
                        transcript, AzureTtsService.VOICE_FEMALE_US));
        when(qualityValidator.isTrustedAudioUrl(null)).thenReturn(false);
        when(ttsService.synthesizeWord(transcript, AzureTtsService.VOICE_FEMALE_US)).thenReturn(mp3);
        when(blobStorageService.uploadAudio(anyString(), org.mockito.ArgumentMatchers.same(mp3),
                org.mockito.ArgumentMatchers.eq("audio/mpeg"))).thenReturn(blobUrl);
        when(qualityValidator.isTrustedAudioUrl(blobUrl)).thenReturn(true);

        Map<String, Object> report = service.generateMissingAudio();

        assertThat(report.get("generated")).isEqualTo(1);
        assertThat(report.get("activated")).isEqualTo(1);
        assertThat(question.getIsActive()).isTrue();
        assertThat(question.getPlacementAudioUrl()).isEqualTo(blobUrl);
        verify(qualityValidator).markMediaPublished(question);
        verify(questionRepository).save(question);
    }

    @Test
    void transientTtsFailureDoesNotDeactivateValidActiveItem() {
        Question question = Question.builder()
                .id(90L)
                .cefrLevel(CefrLevel.C1)
                .skill(Skill.LISTENING)
                .questionType(QuestionType.LISTENING)
                .contentJson("{}")
                .correctAnswer("A limited pilot")
                .isActive(true)
                .build();
        String transcript = "A content-valid transcript that could not be synthesized during this attempt.";
        when(questionRepository.findBySkillAndQuestionType(Skill.LISTENING, QuestionType.LISTENING))
                .thenReturn(List.of(question));
        when(qualityValidator.isApprovedPendingAudio(question)).thenReturn(false);
        when(qualityValidator.validateListeningContent(question)).thenReturn(
                new PlacementQuestionQualityValidator.ListeningPrompt(
                        transcript, AzureTtsService.VOICE_MALE_US));
        when(qualityValidator.isTrustedAudioUrl(null)).thenReturn(false);
        when(ttsService.synthesizeWord(transcript, AzureTtsService.VOICE_MALE_US))
                .thenThrow(new IllegalStateException("Azure unavailable"));

        Map<String, Object> report = service.generateMissingAudio();

        assertThat(report.get("failed")).isEqualTo(1);
        assertThat(report.get("deactivatedInvalid")).isEqualTo(0);
        assertThat(question.getIsActive()).isTrue();
        verify(questionRepository, never()).save(question);
    }
}
