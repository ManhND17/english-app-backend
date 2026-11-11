package com.example.english_app.service.ipa;

import com.example.english_app.service.systemsetting.DefaultSystemSettings;
import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.dto.response.ipa.PronunciationResultResponse;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.event.PronunciationCompletedEvent;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.ipa.IpaExampleWordRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository.WordMaxScoreProjection;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.event.LearningActivityEvents;
import com.example.english_app.service.audio.AudioAssessmentPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.service.audio.AzureAudioAnalysisService;
import com.example.english_app.service.classroom.CourseContentAccess;
import org.mockito.Mockito;
import org.springframework.transaction.annotation.Transactional;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("IpaPronunciationServiceImpl Unit Tests")
class IpaPronunciationServiceImplTest {

    @Mock private AudioAssessmentPort audioAssessmentPort;
    @Mock private IpaExampleWordRepository exampleWordRepository;
    @Mock private PronunciationPracticeLogRepository practiceLogRepository;
    @Mock private UserRepository userRepository;
    @Mock private StudentStatRepository studentStatRepository;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private ObjectMapper objectMapper;
    @Mock private MultipartFile audioFile;
    @Mock private LearningActivityEvents learningActivityEvents;

    private IpaPronunciationStore store;
    private IpaPronunciationServiceImpl pronunciationService;

    private IpaExampleWord mockExampleWord;

    @BeforeEach
    void setUp() throws Exception {
        store = new IpaPronunciationStore(
                practiceLogRepository,
                userRepository,
                studentStatRepository,
                eventPublisher,
                learningActivityEvents,
                DefaultSystemSettings.defaults()
        );
        pronunciationService = new IpaPronunciationServiceImpl(
                audioAssessmentPort,
                exampleWordRepository,
                objectMapper,
                store
        , new CourseContentAccess(Mockito.mock(AssignmentRepository.class), Mockito.mock(UserRepository.class)));
        pronunciationService.resetBurstCounters();
        pronunciationService.setMaxAttemptsPerMinute(20);
        mockExampleWord = IpaExampleWord.builder()
                .id(10L)
                .word("ship")
                .ipaTranscription("ʃɪp")
                .build();

        given(audioFile.getBytes()).willReturn(new byte[]{0x52, 0x49, 0x46, 0x46});
        given(objectMapper.writeValueAsString(any()))
                .willReturn("[{\"phoneme\":\"ʃɪp\",\"accuracyScore\":85,\"color\":\"GREEN\"}]");
        given(practiceLogRepository.save(any(PronunciationPracticeLog.class)))
                .willAnswer(inv -> {
                    PronunciationPracticeLog log = inv.getArgument(0);
                    log.setId(99L);
                    return log;
                });
    }

    @Test
    @DisplayName("assess: Azure SCORED → lưu log, publish event, trả response đúng")
    void assess_azureScored_savesLogAndPublishesEvent() {
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioAssessmentPort.assess(any(), eq("ship"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("ship")
                        .overallScore((short) 85)
                        .accuracyScore((short) 90)
                        .fluencyScore((short) 80)
                        .completenessScore((short) 100)
                        .scoreColor("GREEN")
                        .status("SCORED")
                        .build()
        );

        PronunciationResultResponse result = pronunciationService.assess(1L, 10L, audioFile);

        assertThat(result.overallScore()).isEqualTo((short) 85);
        assertThat(result.fluencyScore()).isEqualTo((short) 80);
        verify(practiceLogRepository).save(any(PronunciationPracticeLog.class));
        ArgumentCaptor<PronunciationCompletedEvent> eventCaptor =
                ArgumentCaptor.forClass(PronunciationCompletedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getXpReward()).isEqualTo(20);
        verify(learningActivityEvents).pronunciationPracticed(eq(1L), any(), any(), any(), eq((short) 85));
    }

    @Test
    @DisplayName("assess: ExampleWord không tồn tại → throw EXAMPLE_WORD_NOT_FOUND")
    void assess_exampleWordNotFound_throwsException() {
        given(exampleWordRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> pronunciationService.assess(1L, 999L, audioFile))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.EXAMPLE_WORD_NOT_FOUND));

        verify(practiceLogRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("assess: Azure UNAVAILABLE → throw PRONUNCIATION_UNAVAILABLE, không lưu log")
    void assess_azureUnavailable_throwsAndDoesNotSaveLog() {
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioAssessmentPort.assess(any(), any())).willReturn(
                PronunciationScoreResult.builder()
                        .word("ship")
                        .status("UNAVAILABLE")
                        .scoreColor("NONE")
                        .build()
        );

        assertThatThrownBy(() -> pronunciationService.assess(1L, 10L, audioFile))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.PRONUNCIATION_UNAVAILABLE));

        verify(practiceLogRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("assess: IOException khi đọc audio → throw AUDIO_PROCESSING_FAILED")
    void assess_ioExceptionOnAudioRead_throwsAudioFailed() throws IOException {
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioFile.getBytes()).willThrow(new IOException("disk error"));

        assertThatThrownBy(() -> pronunciationService.assess(1L, 10L, audioFile))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> assertThat(((AppException) ex).getErrorCode())
                        .isEqualTo(ErrorCode.AUDIO_PROCESSING_FAILED));
    }

    @Test
    void assess_lowScoreBelowThreshold_savesLogWithoutAwardingXp() {
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioAssessmentPort.assess(any(), eq("ship"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("ship")
                        .overallScore((short) 25)
                        .accuracyScore((short) 10)
                        .fluencyScore((short) 15)
                        .completenessScore((short) 100)
                        .scoreColor("RED")
                        .status("SCORED")
                        .build()
        );

        PronunciationResultResponse result = pronunciationService.assess(1L, 10L, audioFile);

        assertThat(result.overallScore()).isEqualTo((short) 25);
        verify(practiceLogRepository).save(any(PronunciationPracticeLog.class));
        verify(eventPublisher, never()).publishEvent(any());
        verify(studentStatRepository).recordActivityDay(eq(1L), any(LocalDate.class));
    }

    @Test
    void assess_repeatingSameWordSameDay_awardsZeroDuplicateXp() {
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioAssessmentPort.assess(any(), eq("ship"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("ship")
                        .overallScore((short) 85)
                        .status("SCORED")
                        .scoreColor("GREEN")
                        .build()
        );
        given(practiceLogRepository.findDailyWordMaxScores(eq(1L), any(), any()))
                .willReturn(List.of(wordScore(10L, (short) 85)));

        pronunciationService.assess(1L, 10L, audioFile);

        verify(practiceLogRepository).save(any(PronunciationPracticeLog.class));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void assess_improvingScoreOnSameWordSameDay_awardsOnlyTierDelta() {
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioAssessmentPort.assess(any(), eq("ship"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("ship")
                        .overallScore((short) 88)
                        .status("SCORED")
                        .scoreColor("GREEN")
                        .build()
        );
        given(practiceLogRepository.findDailyWordMaxScores(eq(1L), any(), any()))
                .willReturn(List.of(wordScore(10L, (short) 65)));

        pronunciationService.assess(1L, 10L, audioFile);

        ArgumentCaptor<PronunciationCompletedEvent> eventCaptor =
                ArgumentCaptor.forClass(PronunciationCompletedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getXpReward()).isEqualTo(5);
    }

    @Test
    void assess_dailyXpCapClampsRewardAndBlocksExcessXp() {
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioAssessmentPort.assess(any(), eq("ship"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("ship")
                        .overallScore((short) 90)
                        .status("SCORED")
                        .scoreColor("GREEN")
                        .build()
        );
        given(practiceLogRepository.findDailyWordMaxScores(eq(1L), any(), any()))
                .willReturn(List.of(
                        wordScore(1L, (short) 70),
                        wordScore(2L, (short) 70),
                        wordScore(3L, (short) 70),
                        wordScore(4L, (short) 70),
                        wordScore(5L, (short) 70),
                        wordScore(6L, (short) 70)
                ));

        pronunciationService.assess(1L, 10L, audioFile);

        ArgumentCaptor<PronunciationCompletedEvent> eventCaptor =
                ArgumentCaptor.forClass(PronunciationCompletedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getXpReward()).isEqualTo(10);
    }

    @Test
    void assess_dailyXpCapFullyReached_awardsZeroXp() {
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioAssessmentPort.assess(any(), eq("ship"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("ship")
                        .overallScore((short) 95)
                        .status("SCORED")
                        .scoreColor("GREEN")
                        .build()
        );
        given(practiceLogRepository.findDailyWordMaxScores(eq(1L), any(), any()))
                .willReturn(List.of(
                        wordScore(1L, (short) 85),
                        wordScore(2L, (short) 85),
                        wordScore(3L, (short) 85),
                        wordScore(4L, (short) 85),
                        wordScore(5L, (short) 85)
                ));

        pronunciationService.assess(1L, 10L, audioFile);

        verify(practiceLogRepository).save(any(PronunciationPracticeLog.class));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void assess_exceedingPerMinuteBurstLimit_rejectsBeforeCallingAzure() {
        pronunciationService.setMaxAttemptsPerMinute(2);
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioAssessmentPort.assess(any(), eq("ship"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("ship")
                        .overallScore((short) 80)
                        .status("SCORED")
                        .scoreColor("GREEN")
                        .build()
        );

        pronunciationService.assess(1L, 10L, audioFile);
        pronunciationService.assess(1L, 10L, audioFile);

        assertThatThrownBy(() -> pronunciationService.assess(1L, 10L, audioFile))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.RATE_LIMIT_EXCEEDED));

        verify(audioAssessmentPort, times(2)).assess(any(), eq("ship"));
    }

    @Test
    void assessMethodIsNotTransactionalWhileStoreRecordMethodIs() throws NoSuchMethodException {
        assertThat(IpaPronunciationServiceImpl.class.getMethod("assess", Long.class, Long.class, MultipartFile.class)
                .isAnnotationPresent(Transactional.class)).isFalse();

        assertThat(IpaPronunciationStore.class.getMethod("recordAssessmentResult",
                Long.class, Long.class, Short.class, Short.class, Short.class, Short.class, Boolean.class, String.class)
                .isAnnotationPresent(Transactional.class)).isTrue();
    }

    @Test
    void assess_azureReturnsPhonemesAndSyllables_mapsToDetailedResponse() {
        IpaExampleWord helloWord = IpaExampleWord.builder()
                .id(20L)
                .word("hello")
                .ipaTranscription("həˈloʊ")
                .build();
        given(exampleWordRepository.findById(20L)).willReturn(Optional.of(helloWord));
        given(audioAssessmentPort.assess(any(), eq("hello"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("hello")
                        .overallScore((short) 92)
                        .accuracyScore((short) 90)
                        .fluencyScore((short) 85)
                        .completenessScore((short) 100)
                        .scoreColor("GREEN")
                        .scoreLevel("EXCELLENT")
                        .status("SCORED")
                        .phonemes(List.of(
                                new PronunciationScoreResult.PhonemeDetailResult("h", (short) 98, null),
                                new PronunciationScoreResult.PhonemeDetailResult("ə", (short) 90, null),
                                new PronunciationScoreResult.PhonemeDetailResult("l", (short) 85, null),
                                new PronunciationScoreResult.PhonemeDetailResult("oʊ", (short) 55, "Mispronunciation")
                        ))
                        .syllables(List.of(
                                new PronunciationScoreResult.SyllableDetailResult("hə", (short) 95),
                                new PronunciationScoreResult.SyllableDetailResult("loʊ", (short) 88)
                        ))
                        .build()
        );

        PronunciationResultResponse result = pronunciationService.assess(1L, 20L, audioFile);

        assertThat(result.overallScore()).isEqualTo((short) 92);
        assertThat(result.scoreLevel()).isEqualTo("EXCELLENT");
        assertThat(result.stressCorrect()).isTrue();

        assertThat(result.syllables()).hasSize(2);
        assertThat(result.syllables().get(0).syllable()).isEqualTo("hə");
        assertThat(result.syllables().get(0).accuracyScore()).isEqualTo((short) 95);
        assertThat(result.syllables().get(0).color()).isEqualTo("GREEN");
        assertThat(result.syllables().get(1).syllable()).isEqualTo("loʊ");
        assertThat(result.syllables().get(1).accuracyScore()).isEqualTo((short) 88);

        assertThat(result.phonemes()).hasSize(4);
        assertThat(result.phonemes().get(0).phoneme()).isEqualTo("h");
        assertThat(result.phonemes().get(0).accuracyScore()).isEqualTo((short) 98);
        assertThat(result.phonemes().get(0).color()).isEqualTo("GREEN");
        assertThat(result.phonemes().get(3).phoneme()).isEqualTo("oʊ");
        assertThat(result.phonemes().get(3).accuracyScore()).isEqualTo((short) 55);
        assertThat(result.phonemes().get(3).color()).isEqualTo("RED");
        assertThat(result.phonemes().get(3).errorType()).isEqualTo("Mispronunciation");

        verify(practiceLogRepository).save(any(PronunciationPracticeLog.class));
    }

    @Test
    void assess_targetPhonemeMispronounced_capsOverallScoreBelowExcellent() {
        IpaPhoneme targetZh = IpaPhoneme.builder()
                .id((short) 36)
                .symbol("ʒ")
                .pronunciationTipVi("Chu môi như âm /ʃ/ nhưng rung dây thanh quản.")
                .build();
        IpaExampleWord measureWord = IpaExampleWord.builder()
                .id(30L)
                .word("measure")
                .ipaTranscription("/ˈmeʒər/")
                .phoneme(targetZh)
                .build();
        given(exampleWordRepository.findById(30L)).willReturn(Optional.of(measureWord));
        given(audioAssessmentPort.assess(any(), eq("measure"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("measure")
                        .overallScore((short) 84)
                        .accuracyScore((short) 84)
                        .fluencyScore((short) 85)
                        .completenessScore((short) 100)
                        .scoreColor("GREEN")
                        .scoreLevel("EXCELLENT")
                        .status("SCORED")
                        .phonemes(List.of(
                                new PronunciationScoreResult.PhonemeDetailResult("m", "m", (short) 95, null),
                                new PronunciationScoreResult.PhonemeDetailResult("ɛ", "ɛ", (short) 92, null),
                                new PronunciationScoreResult.PhonemeDetailResult("ʒ", "z", (short) 40, null),
                                new PronunciationScoreResult.PhonemeDetailResult("ɚ", "ɚ", (short) 90, null)
                        ))
                        .syllables(List.of(
                                new PronunciationScoreResult.SyllableDetailResult("mɛ", (short) 93),
                                new PronunciationScoreResult.SyllableDetailResult("ʒɚ", (short) 65)
                        ))
                        .build()
        );

        PronunciationResultResponse result = pronunciationService.assess(1L, 30L, audioFile);

        assertThat(result.overallScore()).isLessThanOrEqualTo((short) 65);
        assertThat(result.scoreLevel()).isNotEqualTo("EXCELLENT");
        assertThat(result.phonemes().get(2).recognizedPhoneme()).isEqualTo("z");
        assertThat(result.phonemes().get(2).errorType()).isEqualTo("SUBSTITUTION");
        assertThat(result.phonemes().get(2).correctionHint()).contains("Nghe giống âm /z/");
    }

    @Test
    void assess_noSpeechFailure_throwsSpeakingAudioNoSpeech() {
        given(exampleWordRepository.findById(10L)).willReturn(Optional.of(mockExampleWord));
        given(audioAssessmentPort.assess(any(), eq("ship"))).willReturn(
                PronunciationScoreResult.builder()
                        .word("ship")
                        .status("UNAVAILABLE")
                        .failureReason(AzureAudioAnalysisService.FAILURE_NO_SPEECH)
                        .scoreColor("NONE")
                        .build()
        );

        assertThatThrownBy(() -> pronunciationService.assess(1L, 10L, audioFile))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.SPEAKING_AUDIO_NO_SPEECH));

        verify(practiceLogRepository, never()).save(any());
    }

    private static WordMaxScoreProjection wordScore(Long refId, Short maxScore) {
        return new WordMaxScoreProjection() {
            @Override
            public Long getRefId() {
                return refId;
            }

            @Override
            public Short getMaxScore() {
                return maxScore;
            }
        };
    }
}
