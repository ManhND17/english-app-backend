package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.SessionEvaluationResponse;
import com.example.english_app.dto.response.TopicProgressResponse;
import com.example.english_app.dto.response.WrongWordResponse;
import com.example.english_app.dto.response.classroom.StudentPronunciationResponse;
import com.example.english_app.dto.response.classroom.StudentSpeakingSessionResponse;
import com.example.english_app.dto.response.classroom.StudentVocabularyResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.PhonemeType;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.entity.speaking.SpeakingSession;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.gamification.MinigameRoundQuestionRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.ipa.IpaPhonemeRepository;
import com.example.english_app.repository.ipa.PhonemeStatProjection;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.service.gamification.TopicProgressService;
import com.example.english_app.service.speaking.SpeakingSessionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StudentLearningServiceTest {

    private final CourseAccessService courseAccessService = mock(CourseAccessService.class);
    private final StudentVocabularyProgressRepository progressRepository = mock(StudentVocabularyProgressRepository.class);
    private final MinigameRoundRepository roundRepository = mock(MinigameRoundRepository.class);
    private final MinigameRoundQuestionRepository questionRepository = mock(MinigameRoundQuestionRepository.class);
    private final TopicProgressService topicProgressService = mock(TopicProgressService.class);
    private final SpeakingSessionRepository sessionRepository = mock(SpeakingSessionRepository.class);
    private final SpeakingSessionService speakingSessionService = mock(SpeakingSessionService.class);
    private final PronunciationPracticeLogRepository practiceLogRepository = mock(PronunciationPracticeLogRepository.class);
    private final IpaPhonemeRepository phonemeRepository = mock(IpaPhonemeRepository.class);
    private final StudentLearningService service = new StudentLearningService(courseAccessService, progressRepository,
            roundRepository, questionRepository, topicProgressService, sessionRepository, speakingSessionService,
            new ObjectMapper(), practiceLogRepository, phonemeRepository);

    @Test
    void vocabularySummaryCountsEveryStatusAndListsPlayedTopics() {
        Topic travel = Topic.builder().id((short) 4).nameVi("Du lịch").nameEn("Travel").build();
        when(progressRepository.countByStudentIdGroupByStatus(7L)).thenReturn(List.of(
                new Object[]{LearningStatus.LEARNING, 6L}, new Object[]{LearningStatus.MASTERED, 2L}));
        when(progressRepository.countDueReviews(eq(7L), any())).thenReturn(3L);
        when(roundRepository.findPlayedTopics(7L)).thenReturn(List.of(travel));
        when(topicProgressService.progress(7L, travel)).thenReturn(TopicProgressResponse.of(travel)
                .done(5L).total(10L).mastered(2L).build());
        when(roundRepository.averageScoreInTopic(7L, (short) 4)).thenReturn(72.5);
        when(questionRepository.findMostWrongWordsOfStudent(7L, PageRequest.of(0, StudentLearningService.WRONG_WORDS)))
                .thenReturn(List.of(new WrongWordResponse(11L, "itinerary", 4L)));

        StudentVocabularyResponse vocabulary = service.vocabulary(1L, 7L);

        assertEquals(0L, vocabulary.getStatusCounts().get(LearningStatus.NEW));
        assertEquals(6L, vocabulary.getStatusCounts().get(LearningStatus.LEARNING));
        assertEquals(8L, vocabulary.getTotalWords());
        assertEquals(3L, vocabulary.getDueForReview());
        assertThat(vocabulary.getTopics()).singleElement().satisfies(topic -> {
            assertEquals("Du lịch", topic.getNameVi());
            assertEquals(5L, topic.getDone());
            assertEquals(10L, topic.getTotal());
            assertEquals(72.5, topic.getAverageScore());
        });
        assertThat(vocabulary.getFrequentlyWrongWords()).extracting(WrongWordResponse::word).containsExactly("itinerary");
    }

    @Test
    void wordListMapsEachWordWithItsTopic() {
        Topic travel = Topic.builder().id((short) 4).nameVi("Du lịch").build();
        StudentVocabularyProgress progress = StudentVocabularyProgress.builder()
                .vocabulary(Vocabulary.builder().id(11L).word("luggage").definitionVi("Hành lý").topic(travel).build())
                .status(LearningStatus.REVIEWING).correctCount((short) 5).incorrectCount((short) 1)
                .lastPracticedAt(LocalDateTime.of(2026, 10, 16, 9, 0)).build();
        when(progressRepository.findForTeacher(7L, LearningStatus.REVIEWING, (short) 4, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(progress), PageRequest.of(0, 20), 1));

        PageResponse<StudentVocabularyResponse.Word> page =
                service.words(1L, 7L, LearningStatus.REVIEWING, (short) 4, PageRequest.of(0, 20));

        assertThat(page.getContent()).singleElement().satisfies(word -> {
            assertEquals("luggage", word.getWord());
            assertEquals("Du lịch", word.getTopicName());
            assertEquals((short) 1, word.getIncorrectCount());
        });
        assertEquals(0, page.getCurrentPage()); // counts from 0, like the page request parameter
    }

    @Test
    void speakingSessionsCarryScoresAndTheAiOverallComment() {
        SpeakingScenario scenario = new SpeakingScenario();
        scenario.setId(5);
        scenario.setTitleVi("Đặt phòng khách sạn");
        scenario.setCefrLevel(CefrLevel.A2);
        SpeakingSession evaluated = SpeakingSession.builder().id(40L).scenario(scenario).status("COMPLETED")
                .startedAt(LocalDateTime.of(2026, 10, 16, 9, 0)).endedAt(LocalDateTime.of(2026, 10, 16, 9, 6))
                .fluencyScore((short) 70).hintUsedCount((short) 1)
                .evaluationJson("{\"general_feedback\":{\"strengths\":\"Phát âm rõ\",\"overall_feedback\":\"Tốt, luyện thêm câu hỏi.\"}}")
                .build();
        SpeakingSession ongoing = SpeakingSession.builder().id(41L).scenario(scenario).status("ONGOING")
                .startedAt(LocalDateTime.of(2026, 10, 16, 10, 0)).build();
        when(sessionRepository.findByStudentIdOrderByStartedAtDescIdDesc(7L, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(ongoing, evaluated), PageRequest.of(0, 10), 2));

        PageResponse<StudentSpeakingSessionResponse> page = service.speakingSessions(1L, 7L, PageRequest.of(0, 10));

        StudentSpeakingSessionResponse first = page.getContent().get(0);
        assertNull(first.getDurationSeconds());
        assertNull(first.getOverallFeedback());
        StudentSpeakingSessionResponse second = page.getContent().get(1);
        assertEquals("Đặt phòng khách sạn", second.getScenarioTitle());
        assertEquals("A2", second.getCefrLevel());
        assertEquals(360, second.getDurationSeconds());
        assertEquals("Tốt, luyện thêm câu hỏi.", second.getOverallFeedback());
    }

    @Test
    void sessionReportIsReadAsTheStudentsOwnSession() {
        SessionEvaluationResponse report = SessionEvaluationResponse.builder().sessionId(40L).build();
        when(speakingSessionService.reportFor(40L, 7L)).thenReturn(report);

        assertSame(report, service.speakingSession(1L, 7L, 40L));
    }

    @Test
    void pronunciationListsPractisedPhonemesWeakestFirst() {
        PronunciationPracticeLogRepository.PracticeTotals totals = mock(PronunciationPracticeLogRepository.PracticeTotals.class);
        when(totals.getPracticeCount()).thenReturn(9L);
        when(totals.getAverageScore()).thenReturn(71.666);
        when(practiceLogRepository.findTotalsByStudentId(7L)).thenReturn(totals);
        List<PhonemeStatProjection> stats = List.of(stat((short) 1, 88.0, 6L), stat((short) 2, 52.5, 3L));
        when(practiceLogRepository.findPhonemeStatsByStudentId(7L)).thenReturn(stats);
        when(phonemeRepository.findAllById(List.of((short) 1, (short) 2))).thenReturn(List.of(
                IpaPhoneme.builder().id((short) 1).symbol("i:").nameVi("i dài").phonemeType(PhonemeType.VOWEL_MONO).build(),
                IpaPhoneme.builder().id((short) 2).symbol("θ").nameVi("th vô thanh").phonemeType(PhonemeType.CONSONANT)
                        .isCommonVnError(true).build()));
        when(phonemeRepository.count()).thenReturn(44L);

        StudentPronunciationResponse pronunciation = service.pronunciation(1L, 7L);

        assertEquals(9L, pronunciation.getPracticeCount());
        assertEquals(71.7, pronunciation.getAverageScore());
        assertEquals(2L, pronunciation.getPhonemesPracticed());
        assertEquals(44L, pronunciation.getPhonemesTotal());
        assertThat(pronunciation.getPhonemes()).extracting(StudentPronunciationResponse.Phoneme::getSymbol).containsExactly("θ", "i:");
        assertThat(pronunciation.getPhonemes().get(0).isCommonVietnameseError()).isTrue();
    }

    @Test
    void pronunciationPracticesCarryTheWordAndItsPhoneme() {
        IpaPhoneme theta = IpaPhoneme.builder().id((short) 2).symbol("θ").build();
        Object[] row = {PronunciationPracticeLog.builder().id(50L).overallScore((short) 64).stressCorrect(true).build(),
                IpaExampleWord.builder().id(3L).word("think").ipaTranscription("/θɪŋk/").phoneme(theta).build(), theta};
        when(practiceLogRepository.findPracticesForTeacher(7L, (short) 2, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.<Object[]>of(row), PageRequest.of(0, 20), 1));

        PageResponse<StudentPronunciationResponse.Practice> page =
                service.pronunciationPractices(1L, 7L, (short) 2, PageRequest.of(0, 20));

        assertThat(page.getContent()).singleElement().satisfies(practice -> {
            assertEquals("think", practice.getWord());
            assertEquals("θ", practice.getPhonemeSymbol());
            assertEquals((short) 64, practice.getOverallScore());
        });
    }

    private static PhonemeStatProjection stat(short phonemeId, double average, long count) {
        PhonemeStatProjection stat = mock(PhonemeStatProjection.class);
        when(stat.getPhonemeId()).thenReturn(phonemeId);
        when(stat.getAvgScore()).thenReturn(average);
        when(stat.getPracticeCount()).thenReturn(count);
        return stat;
    }

    @Test
    void teacherWithoutTheStudentSeesNothing() {
        doThrow(ErrorCode.COURSE_ACCESS_DENIED.toException()).when(courseAccessService).requireStudentViewer(2L, 7L);

        AppException error = assertThrows(AppException.class, () -> service.vocabulary(2L, 7L));

        assertEquals(ErrorCode.COURSE_ACCESS_DENIED, error.getErrorCode());
        verifyNoInteractions(progressRepository, sessionRepository, speakingSessionService);
    }
}
