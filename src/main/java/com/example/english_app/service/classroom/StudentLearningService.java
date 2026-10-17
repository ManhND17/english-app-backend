package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.SessionEvaluationResponse;
import com.example.english_app.dto.response.TopicProgressResponse;
import com.example.english_app.dto.response.classroom.StudentPronunciationResponse;
import com.example.english_app.dto.response.classroom.StudentSpeakingSessionResponse;
import com.example.english_app.dto.response.classroom.StudentVocabularyResponse;
import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.ipa.IpaExampleWord;
import com.example.english_app.entity.ipa.IpaPhoneme;
import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import com.example.english_app.entity.speaking.SpeakingSession;
import com.example.english_app.entity.vocabulary.StudentVocabularyProgress;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.repository.gamification.MinigameRoundQuestionRepository;
import com.example.english_app.repository.gamification.MinigameRoundRepository;
import com.example.english_app.repository.ipa.IpaPhonemeRepository;
import com.example.english_app.repository.ipa.PhonemeStatProjection;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.service.gamification.TopicProgressService;
import com.example.english_app.service.speaking.SpeakingSessionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What a teacher sees of one student's learning outside the class: vocabulary (status of the words, topics played,
 * words answered wrong), pronunciation (IPA practice by phoneme) and speaking practice (sessions and the AI's report). Same access as the progress endpoint.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentLearningService {

    static final int WRONG_WORDS = 10;

    private final CourseAccessService courseAccessService;
    private final StudentVocabularyProgressRepository progressRepository;
    private final MinigameRoundRepository roundRepository;
    private final MinigameRoundQuestionRepository questionRepository;
    private final TopicProgressService topicProgressService;
    private final SpeakingSessionRepository sessionRepository;
    private final SpeakingSessionService speakingSessionService;
    private final ObjectMapper objectMapper;
    private final PronunciationPracticeLogRepository practiceLogRepository;
    private final IpaPhonemeRepository phonemeRepository;

    public StudentVocabularyResponse vocabulary(Long actorId, Long studentId) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        Map<LearningStatus, Long> counts = new EnumMap<>(LearningStatus.class);
        for (LearningStatus status : LearningStatus.values()) {
            counts.put(status, 0L);
        }
        for (Object[] row : progressRepository.countByStudentIdGroupByStatus(studentId)) {
            counts.put((LearningStatus) row[0], (Long) row[1]);
        }
        List<StudentVocabularyResponse.Topic> topics = roundRepository.findPlayedTopics(studentId).stream()
                .map(topic -> topicSummary(studentId, topic))
                .toList();
        return StudentVocabularyResponse.builder()
                .statusCounts(counts)
                .totalWords(counts.values().stream().mapToLong(Long::longValue).sum())
                .dueForReview(progressRepository.countDueReviews(studentId, LocalDateTime.now()))
                .topics(topics)
                .frequentlyWrongWords(questionRepository.findMostWrongWordsOfStudent(studentId,
                        PageRequest.of(0, WRONG_WORDS)))
                .build();
    }

    /** IPA practice totals and every phoneme practised, weakest (lowest average) first. */
    public StudentPronunciationResponse pronunciation(Long actorId, Long studentId) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        PronunciationPracticeLogRepository.PracticeTotals totals = practiceLogRepository.findTotalsByStudentId(studentId);
        List<PhonemeStatProjection> stats = practiceLogRepository.findPhonemeStatsByStudentId(studentId);
        Map<Short, IpaPhoneme> phonemes = phonemeRepository.findAllById(stats.stream().map(PhonemeStatProjection::getPhonemeId).toList())
                .stream().collect(Collectors.toMap(IpaPhoneme::getId, Function.identity()));
        List<StudentPronunciationResponse.Phoneme> rows = stats.stream()
                .filter(stat -> phonemes.containsKey(stat.getPhonemeId()))
                .map(stat -> {
                    IpaPhoneme phoneme = phonemes.get(stat.getPhonemeId());
                    return StudentPronunciationResponse.Phoneme.builder()
                            .phonemeId(phoneme.getId())
                            .symbol(phoneme.getSymbol())
                            .nameVi(phoneme.getNameVi())
                            .type(phoneme.getPhonemeType())
                            .commonVietnameseError(Boolean.TRUE.equals(phoneme.getIsCommonVnError()))
                            .practiceCount(stat.getPracticeCount())
                            .averageScore(round(stat.getAvgScore()))
                            .bestScore(stat.getMaxScore())
                            .build();
                })
                .sorted(Comparator.comparing(StudentPronunciationResponse.Phoneme::getAverageScore,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        return StudentPronunciationResponse.builder()
                .practiceCount(totals == null || totals.getPracticeCount() == null ? 0 : totals.getPracticeCount())
                .averageScore(totals == null ? null : round(totals.getAverageScore()))
                .lastPracticedAt(totals == null ? null : totals.getLastPracticedAt())
                .phonemesPracticed(rows.size())
                .phonemesTotal(phonemeRepository.count())
                .phonemes(rows)
                .build();
    }

    /** The student's IPA attempts, newest first, optionally of one phoneme. */
    public PageResponse<StudentPronunciationResponse.Practice> pronunciationPractices(Long actorId, Long studentId,
                                                                                      Short phonemeId, Pageable pageable) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        return toPage(practiceLogRepository.findPracticesForTeacher(studentId, phonemeId, pageable), row -> {
            PronunciationPracticeLog log = (PronunciationPracticeLog) row[0];
            IpaExampleWord word = (IpaExampleWord) row[1];
            IpaPhoneme phoneme = (IpaPhoneme) row[2];
            return StudentPronunciationResponse.Practice.builder()
                    .id(log.getId())
                    .practicedAt(log.getPracticedAt())
                    .word(word.getWord())
                    .ipaTranscription(word.getIpaTranscription())
                    .meaningVi(word.getMeaningVi())
                    .phonemeId(phoneme.getId())
                    .phonemeSymbol(phoneme.getSymbol())
                    .overallScore(log.getOverallScore())
                    .fluencyScore(log.getFluencyScore())
                    .completenessScore(log.getCompletenessScore())
                    .stressCorrect(log.getStressCorrect())
                    .build();
        });
    }

    /** The student's words, most recently practised first, optionally of one status and/or one topic. */
    public PageResponse<StudentVocabularyResponse.Word> words(Long actorId, Long studentId, LearningStatus status,
                                                              Short topicId, Pageable pageable) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        Page<StudentVocabularyProgress> page = progressRepository.findForTeacher(studentId, status, topicId, pageable);
        return toPage(page, progress -> StudentVocabularyResponse.Word.builder()
                .vocabularyId(progress.getVocabulary().getId())
                .word(progress.getVocabulary().getWord())
                .definitionVi(progress.getVocabulary().getDefinitionVi())
                .topicName(progress.getVocabulary().getTopic() == null ? null
                        : progress.getVocabulary().getTopic().getNameVi())
                .status(progress.getStatus())
                .correctCount(progress.getCorrectCount())
                .incorrectCount(progress.getIncorrectCount())
                .lastPracticedAt(progress.getLastPracticedAt())
                .nextReviewAt(progress.getNextReviewAt())
                .build());
    }

    /** The student's speaking sessions, newest first, with the scores and the AI's short comment. */
    public PageResponse<StudentSpeakingSessionResponse> speakingSessions(Long actorId, Long studentId,
                                                                         Pageable pageable) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        return toPage(sessionRepository.findByStudentIdOrderByStartedAtDescIdDesc(studentId, pageable),
                session -> StudentSpeakingSessionResponse.builder()
                        .sessionId(session.getId())
                        .scenarioId(session.getScenario().getId())
                        .scenarioTitle(session.getScenario().getTitleVi())
                        .cefrLevel(session.getScenario().getCefrLevel() == null ? null
                                : session.getScenario().getCefrLevel().name())
                        .status(session.getStatus())
                        .startedAt(session.getStartedAt())
                        .endedAt(session.getEndedAt())
                        .durationSeconds(durationSeconds(session))
                        .taskCompletionScore(session.getTaskCompletionScore())
                        .fluencyScore(session.getFluencyScore())
                        .intonationScore(session.getIntonationScore())
                        .hintUsedCount(session.getHintUsedCount())
                        .overallFeedback(overallFeedback(session.getEvaluationJson()))
                        .build());
    }

    /** The full report of one of the student's sessions: scores, the AI's evaluation and the transcript. */
    public SessionEvaluationResponse speakingSession(Long actorId, Long studentId, Long sessionId) {
        courseAccessService.requireStudentViewer(actorId, studentId);
        // reportFor checks that the session belongs to the student, so another student's id finds nothing.
        return speakingSessionService.reportFor(sessionId, studentId);
    }

    private StudentVocabularyResponse.Topic topicSummary(Long studentId, Topic topic) {
        TopicProgressResponse progress = topicProgressService.progress(studentId, topic);
        return StudentVocabularyResponse.Topic.builder()
                .topicId(topic.getId())
                .nameVi(topic.getNameVi())
                .nameEn(topic.getNameEn())
                .done(progress.getDone())
                .total(progress.getTotal())
                .mastered(progress.getMastered())
                .averageScore(roundRepository.averageScoreInTopic(studentId, topic.getId()))
                .build();
    }

    private static Double round(Double value) {
        return value == null ? null : Math.round(value * 10) / 10.0;
    }

    private static Integer durationSeconds(SpeakingSession session) {
        if (session.getStartedAt() == null || session.getEndedAt() == null
                || session.getEndedAt().isBefore(session.getStartedAt())) {
            return null;
        }
        return (int) Duration.between(session.getStartedAt(), session.getEndedAt()).toSeconds();
    }

    /** general_feedback.overall_feedback of the AI report (SpeakingAiClient), wherever it sits in the JSON. */
    private String overallFeedback(String evaluationJson) {
        if (evaluationJson == null || evaluationJson.isBlank()) {
            return null;
        }
        try {
            JsonNode value = objectMapper.readTree(evaluationJson).findValue("overall_feedback");
            return value != null && value.isTextual() ? value.asText() : null;
        } catch (Exception e) {
            log.warn("Unreadable speaking evaluation JSON; no feedback shown");
            return null;
        }
    }

    private static <T, R> PageResponse<R> toPage(Page<T> page, Function<T, R> mapper) {
        return PageResponse.<R>builder()
                .content(page.getContent().stream().map(mapper).toList())
                .currentPage(page.getNumber() + 1)
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .build();
    }
}
