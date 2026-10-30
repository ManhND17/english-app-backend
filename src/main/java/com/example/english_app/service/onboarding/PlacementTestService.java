package com.example.english_app.service.onboarding;

import com.example.english_app.dto.request.adaptive.LearningEventRequest;
import com.example.english_app.dto.response.PlacementResultResponse;
import com.example.english_app.dto.response.PlacementPronunciationAnswerResponse;
import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearningEventSource;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.question.Question;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.question.PlacementTestAnswerRepository;
import com.example.english_app.repository.question.PlacementTestSessionRepository;
import com.example.english_app.repository.question.QuestionRepository;
import com.example.english_app.dto.request.PlacementAnswerRequest;
import com.example.english_app.dto.response.PlacementQuestionResponse;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.event.LearningEventOutboxService;
import com.example.english_app.service.assessment.SessionScore;
import com.example.english_app.service.onboarding.PlacementResultFactory.SkillScores;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PlacementTestService {

    public record PronunciationSubmissionPreparation(
            String referenceText,
            PlacementPronunciationAnswerResponse replayResponse) {
    }

    @Value("${onboarding.placement.max-questions:20}")
    private int maxPlacementQuestions;

    @Value("${final-test.max-questions:25}")
    private int finalTestMaxQuestions;

    private static final Skill[] SKILL_BLUEPRINT = {
            Skill.VOCABULARY, Skill.GRAMMAR, Skill.READING, Skill.LISTENING, Skill.PRONUNCIATION
    };

    private final PlacementTestSessionRepository sessionRepository;
    private final PlacementTestAnswerRepository answerRepository;
    private final QuestionRepository questionRepository;
    private final OnboardingRepository onboardingRepository;
    private final PlacementResultFactory resultFactory;
    private final PlacementQuestionContentMapper questionContentMapper;
    private final PlacementSessionExpiryService expiryService;
    private final UserRepository userRepository;
    private final RoadmapJobService roadmapJobService;
    private final LearningEventOutboxService learningEventOutboxService;
    private final ObjectMapper objectMapper;

    public PlacementQuestionResponse startTest(Long userId) {
        var existingOnboarding = onboardingRepository.findByStudentId(userId);
        requireGoalSurvey(existingOnboarding.orElse(null));
        if (existingOnboarding.isPresent() && existingOnboarding.get().getPlacementCefrLevel() != null) {
            PlacementResultResponse result = getResult(userId);
            return PlacementQuestionResponse.builder()
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(result)
                    .nextQuestion(null)
                    .build();
        }

        Optional<PlacementTestSession> existing = sessionRepository
                .findTopByStudentIdAndPurposeAndIsCompletedFalseOrderByStartedAtDesc(userId, TestPurpose.PLACEMENT);

        if (existing.isPresent()) {
            PlacementTestSession session = existing.get();
            if (isLegacySession(session)) {
                log.warn("Closing legacy placement session {} for user {} before starting the 20-question flow",
                        session.getId(), userId);
                session.setIsCompleted(true);
                session.setCurrentQuestionId(null);
                sessionRepository.save(session);
                return startNewSession(userId);
            }
            if (session.isExpired()) {
                log.warn("Session {} expired for user {} with {} answers. Starting a fresh attempt.",
                        session.getId(), userId, session.getCurrentQuestionIndex());
                session.setIsCompleted(true);
                session.setCurrentQuestionId(null);
                sessionRepository.save(session);
            } else {
                return getNextQuestion(session.getId(), userId);
            }
        }

        return startNewSession(userId);
    }

    public PlacementResultResponse skipTest(Long userId) {
        // Serialize repeated skip requests, then lock the active attempt so skip cannot race the
        // twentieth answer and overwrite a legitimately calculated result.
        com.example.english_app.entity.user.User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        StudentOnboarding onboarding = onboardingRepository.findByStudentId(userId)
                .orElseGet(() -> StudentOnboarding.builder().student(user).build());
        requireGoalSurvey(onboarding);

        if (onboarding.getPlacementCefrLevel() != null) {
            throw ErrorCode.PLACEMENT_TEST_ALREADY_COMPLETED.toException();
        }

        Optional<PlacementTestSession> skippedSession = sessionRepository
                .findActiveByStudentIdAndPurposeForUpdate(userId, TestPurpose.PLACEMENT);
        skippedSession.ifPresent(s -> {
                    s.setIsCompleted(true);
                    s.setCurrentQuestionId(null);
                });

        short baselineScore = 20;
        onboarding.setPlacementCefrLevel(CefrLevel.A1);
        onboarding.setIsPlacementSkipped(true);
        onboarding.setPlacementVocabScore(baselineScore);
        onboarding.setPlacementGrammarScore(baselineScore);
        onboarding.setPlacementReadingScore(baselineScore);
        onboarding.setPlacementListeningScore(baselineScore);
        onboarding.setPlacementPronunciationScore(baselineScore);
        onboarding.setPlacementVocabCefr(CefrLevel.A1);
        onboarding.setPlacementGrammarCefr(CefrLevel.A1);
        onboarding.setPlacementReadingCefr(CefrLevel.A1);
        onboarding.setPlacementListeningCefr(CefrLevel.A1);
        onboarding.setPlacementPronunciationCefr(CefrLevel.A1);
        onboarding.setPlacementCompletedAt(LocalDateTime.now());
        queueRoadmapGeneration(onboarding, userId, CefrLevel.A1);
        publishPlacementCompleted(
                onboarding,
                skippedSession.map(PlacementTestSession::getId).orElse(null));

        log.info("Placement test skipped for user {}. Assigned default CEFR: A1 with baseline scores: {}", userId,
                baselineScore);

        SkillScores scores = SkillScores.builder()
                .vocab(baselineScore)
                .grammar(baselineScore)
                .reading(baselineScore)
                .listening(baselineScore)
                .pronunciation(baselineScore)
                .build();

        Map<Skill, CefrLevel> skillCefrs = new EnumMap<>(Skill.class);
        for (Skill s : SKILL_BLUEPRINT) {
            skillCefrs.put(s, CefrLevel.A1);
        }

        return resultFactory.buildResponse(
                CefrLevel.A1,
                skillCefrs,
                scores,
                Collections.emptyList(),
                null,
                false,
                true);
    }

    public PlacementQuestionResponse getNextQuestion(Long sessionId, Long userId) {
        return getNextQuestion(sessionId, userId, TestPurpose.PLACEMENT);
    }

    public PlacementQuestionResponse getNextQuestion(Long sessionId, Long userId, TestPurpose purpose) {
        rejectAndCommitIfExpired(sessionId, userId, purpose);
        PlacementTestSession session = requireSessionForUpdate(sessionId, userId, purpose);
        ensureSessionCanAcceptAnswer(session);

        int answeredCount = session.getCurrentQuestionIndex();
        if (answeredCount >= maxQuestions(session.getPurpose())) {
            throw ErrorCode.PLACEMENT_TEST_ALREADY_COMPLETED.toException();
        }

        if (session.getCurrentQuestionId() != null) {
            Question assigned = questionRepository.findById(session.getCurrentQuestionId())
                    .orElseThrow(() -> ErrorCode.SYSTEM_ERROR.toException());
            return buildQuestionResponse(session, answeredCount, assigned);
        }

        Skill targetSkill = getTargetSkill(answeredCount);
        CefrLevel currentLevel = getSkillEstimate(session, targetSkill);
        Question next = pickNextQuestion(session, targetSkill, currentLevel);
        session.setCurrentQuestionId(next.getId());
        sessionRepository.save(session);

        return buildQuestionResponse(session, answeredCount, next);
    }

    public PlacementQuestionResponse submitAnswer(Long userId, PlacementAnswerRequest request) {
        if (request.getSubmissionId() == null) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        String requestHash = PlacementSubmissionHasher.answer(
                request.getSessionId(), request.getQuestionId(),
                request.getAnswerGiven(), request.getTimeSpentMs());

        rejectAndCommitIfExpired(request.getSessionId(), userId, TestPurpose.PLACEMENT);
        PlacementTestSession session = requireSessionForUpdate(request.getSessionId(), userId, TestPurpose.PLACEMENT);
        PlacementTestAnswer replay = findReplayCandidate(
                request.getSessionId(), request.getQuestionId(), request.getSubmissionId(),
                requestHash, "ANSWER");
        if (replay != null) {
            return replayAnswerResponse(session, userId, replay);
        }
        ensureSessionCanAcceptAnswer(session);

        Question question = requireAssignedQuestion(session, request.getQuestionId(), false);

        boolean isCorrect = question.getCorrectAnswer()
                .equalsIgnoreCase(request.getAnswerGiven() != null ? request.getAnswerGiven().trim() : "");

        Question next = advanceSessionAndAssignNext(session, question, isCorrect);

        answerRepository.save(PlacementTestAnswer.builder()
                .session(session)
                .question(question)
                .answerGiven(request.getAnswerGiven())
                .isCorrect(isCorrect)
                .timeSpentMs(request.getTimeSpentMs())
                .submissionId(request.getSubmissionId())
                .requestHash(requestHash)
                .submissionType("ANSWER")
                .answeredAt(LocalDateTime.now())
                .build());
        sessionRepository.save(session);

        int answeredCount = session.getCurrentQuestionIndex();
        if (answeredCount == maxQuestions(session.getPurpose())) {
            answerRepository.flush();
            PlacementResultResponse result = completeTestInternal(session, userId);
            return PlacementQuestionResponse.builder()
                    .sessionId(session.getId())
                    .submittedQuestionId(request.getQuestionId())
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(result)
                    .previousAnswerCorrect(isCorrect)
                    .nextQuestion(null)
                    .build();
        }

        PlacementQuestionResponse response = buildQuestionResponse(session, answeredCount, next);
        response.setSubmittedQuestionId(request.getQuestionId());
        response.setSessionStatus("IN_PROGRESS");
        response.setPreviousAnswerCorrect(isCorrect);
        return response;
    }

    @Transactional(readOnly = true)
    public PronunciationSubmissionPreparation preparePronunciationSubmission(
            Long userId,
            Long sessionId,
            Long questionId,
            UUID submissionId,
            String requestHash) {
        if (submissionId == null) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        PlacementTestSession session = requireSession(sessionId, userId, TestPurpose.PLACEMENT);
        PlacementTestAnswer replay = findReplayCandidate(
                sessionId, questionId, submissionId, requestHash, "PRONUNCIATION");
        if (replay != null) {
            return new PronunciationSubmissionPreparation(
                    replay.getQuestion().getCorrectAnswer(),
                    replayPronunciationResponse(session, userId, replay));
        }
        rejectAndCommitIfExpired(sessionId, userId, TestPurpose.PLACEMENT);
        if (Boolean.TRUE.equals(session.getIsCompleted())) {
            throw ErrorCode.PLACEMENT_TEST_ALREADY_COMPLETED.toException();
        }
        if (session.isExpired()) {
            throw ErrorCode.PLACEMENT_TEST_EXPIRED.toException();
        }
        String referenceText = requireAssignedQuestion(session, questionId, true).getCorrectAnswer();
        return new PronunciationSubmissionPreparation(referenceText, null);
    }

    public PlacementPronunciationAnswerResponse recordPronunciationAssessment(
            Long userId,
            Long sessionId,
            Long questionId,
            UUID submissionId,
            String requestHash,
            PronunciationScoreResult pronunciationResult) {

        if (submissionId == null || requestHash == null) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        if (pronunciationResult == null
                || !"SCORED".equals(pronunciationResult.getStatus())
                || pronunciationResult.getOverallScore() == null) {
            throw ErrorCode.PRONUNCIATION_UNAVAILABLE.toException();
        }

        rejectAndCommitIfExpired(sessionId, userId, TestPurpose.PLACEMENT);
        PlacementTestSession session = requireSessionForUpdate(sessionId, userId, TestPurpose.PLACEMENT);
        PlacementTestAnswer replay = findReplayCandidate(
                sessionId, questionId, submissionId, requestHash, "PRONUNCIATION");
        if (replay != null) {
            return replayPronunciationResponse(session, userId, replay);
        }
        ensureSessionCanAcceptAnswer(session);

        Question question = requireAssignedQuestion(session, questionId, true);
        boolean isCorrect = pronunciationResult.getOverallScore() != null
                && pronunciationResult.getOverallScore() >= 60;
        Question next = advanceSessionAndAssignNext(session, question, isCorrect);

        answerRepository.save(PlacementTestAnswer.builder()
                .session(session)
                .question(question)
                .answerGiven(question.getCorrectAnswer())
                .isCorrect(isCorrect)
                .timeSpentMs(null)
                .submissionId(submissionId)
                .requestHash(requestHash)
                .submissionType("PRONUNCIATION")
                .pronunciationOverallScore(pronunciationResult.getOverallScore())
                .pronunciationAccuracyScore(pronunciationResult.getAccuracyScore())
                .pronunciationFluencyScore(pronunciationResult.getFluencyScore())
                .pronunciationCompletenessScore(pronunciationResult.getCompletenessScore())
                .answeredAt(LocalDateTime.now())
                .build());
        sessionRepository.save(session);

        if (session.getCurrentQuestionIndex() == maxQuestions(session.getPurpose())) {
            answerRepository.flush();
            PlacementResultResponse placementResult = completeTestInternal(session, userId);
            return PlacementPronunciationAnswerResponse.builder()
                    .sessionId(sessionId)
                    .submittedQuestionId(questionId)
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(placementResult)
                    .pronunciationResult(pronunciationResult)
                    .nextQuestion(null)
                    .build();
        }

        PlacementQuestionResponse nextResponse = buildQuestionResponse(
                session, session.getCurrentQuestionIndex(), next);
        nextResponse.setSubmittedQuestionId(questionId);
        nextResponse.setPreviousAnswerCorrect(isCorrect);

        return PlacementPronunciationAnswerResponse.builder()
                .sessionId(sessionId)
                .submittedQuestionId(questionId)
                .sessionStatus("IN_PROGRESS")
                .isTestCompleted(false)
                .pronunciationResult(pronunciationResult)
                .nextQuestion(nextResponse)
                .build();
    }

    public PlacementResultResponse completeTest(Long sessionId, Long userId) {
        rejectAndCommitIfExpired(sessionId, userId, TestPurpose.PLACEMENT);
        PlacementTestSession session = requireSessionForUpdate(sessionId, userId, TestPurpose.PLACEMENT);

        if (session.getIsCompleted()) {
            return getResult(userId);
        }

        return completeTestInternal(session, userId);
    }

    private PlacementResultResponse completeTestInternal(PlacementTestSession session, Long userId) {
        List<PlacementTestAnswer> answers = answerRepository.findBySessionIdOrderByAnsweredAtAsc(session.getId());
        int questionLimit = maxQuestions(session.getPurpose());
        if (answers.size() != questionLimit
                || session.getCurrentQuestionIndex() != questionLimit) {
            log.warn("Rejected early placement completion: sessionId={}, persistedAnswers={}, index={}, expected={}",
                    session.getId(), answers.size(), session.getCurrentQuestionIndex(), questionLimit);
            throw ErrorCode.PLACEMENT_TEST_INCOMPLETE.toException();
        }

        // Defense in depth for sessions created by an older application version or callers that
        // bypassed /start. Never publish a placement result/roadmap without its goal snapshot.
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(userId)
                .orElseThrow(() -> ErrorCode.GOAL_SURVEY_REQUIRED.toException());
        requireGoalSurvey(onboarding);

        session.setIsCompleted(true);
        session.setCurrentQuestionId(null);
        sessionRepository.save(session);

        SessionScore result = scoreSession(session, answers);
        SkillScores scores = result.scores();
        Map<Skill, CefrLevel> skillCefrs = result.skillCefrs();
        CefrLevel finalLevel = result.overall();

        onboarding.setPlacementCefrLevel(finalLevel);
        onboarding.setIsPlacementSkipped(false);
        onboarding.setPlacementVocabScore(scores.getVocab());
        onboarding.setPlacementGrammarScore(scores.getGrammar());
        onboarding.setPlacementReadingScore(scores.getReading());
        onboarding.setPlacementListeningScore(scores.getListening());
        onboarding.setPlacementPronunciationScore(scores.getPronunciation());

        onboarding.setPlacementVocabCefr(skillCefrs.get(Skill.VOCABULARY));
        onboarding.setPlacementGrammarCefr(skillCefrs.get(Skill.GRAMMAR));
        onboarding.setPlacementReadingCefr(skillCefrs.get(Skill.READING));
        onboarding.setPlacementListeningCefr(skillCefrs.get(Skill.LISTENING));
        onboarding.setPlacementPronunciationCefr(skillCefrs.get(Skill.PRONUNCIATION));

        onboarding.setPlacementCompletedAt(LocalDateTime.now());
        queueRoadmapGeneration(onboarding, userId, finalLevel);
        publishPlacementCompleted(onboarding, session.getId());

        log.info("Placement test completed for user {}. Overall CEFR: {}, Skill CEFRs: {}",
                userId, finalLevel, skillCefrs);

        return resultFactory.buildResponse(finalLevel, skillCefrs, scores, answers, null, false);
    }

    public SessionScore scoreSession(PlacementTestSession session, List<PlacementTestAnswer> answers) {
        SkillScores scores = resultFactory.calculateAllSkills(answers);
        // Bound each estimate by the hardest level the learner actually saw. This prevents a
        // four-correct A2→B1→B2→C1 path from being reported as C2 without any C2 evidence.
        Map<Skill, CefrLevel> skillCefrs = getEvidenceBoundedSkillEstimates(session, answers);
        CefrLevel overall = resultFactory.calculateFinalCefrMedian(skillCefrs);
        return new SessionScore(overall, skillCefrs, scores);
    }

    private void queueRoadmapGeneration(
            StudentOnboarding onboarding,
            Long userId,
            CefrLevel level) {
        roadmapJobService.requestNewVersion(onboarding, userId, level);
    }

    private void publishPlacementCompleted(StudentOnboarding onboarding, Long sessionId) {
        ObjectNode skills = objectMapper.createObjectNode();
        addPlacementSkill(skills, "VOCABULARY",
                onboarding.getPlacementVocabScore(), onboarding.getPlacementVocabCefr());
        addPlacementSkill(skills, "GRAMMAR",
                onboarding.getPlacementGrammarScore(), onboarding.getPlacementGrammarCefr());
        addPlacementSkill(skills, "READING",
                onboarding.getPlacementReadingScore(), onboarding.getPlacementReadingCefr());
        addPlacementSkill(skills, "LISTENING",
                onboarding.getPlacementListeningScore(), onboarding.getPlacementListeningCefr());
        addPlacementSkill(skills, "PRONUNCIATION",
                onboarding.getPlacementPronunciationScore(), onboarding.getPlacementPronunciationCefr());

        ObjectNode payload = objectMapper.createObjectNode()
                .put("overallCefr", onboarding.getPlacementCefrLevel().name())
                .put("skipped", Boolean.TRUE.equals(onboarding.getIsPlacementSkipped()));
        payload.set("skills", skills);

        learningEventOutboxService.saveOutbox(LearningEventRequest.builder()
                .studentId(onboarding.getStudent().getId())
                .eventType(LearningEventType.PLACEMENT_COMPLETED)
                .source(LearningEventSource.PLACEMENT_SESSION)
                .sourceReference("PLACEMENT:" + onboarding.getRoadmapGenerationVersion())
                .entityType("PLACEMENT_SESSION")
                .entityId(sessionId)
                .schemaVersion((short) 1)
                .occurredAt(onboarding.getPlacementCompletedAt())
                .payload(payload)
                .build());
    }

    private void addPlacementSkill(
            ObjectNode skills,
            String skill,
            Short score,
            CefrLevel cefr) {
        if (score == null) return;
        ObjectNode value = objectMapper.createObjectNode().put("score", score);
        if (cefr != null) value.put("cefr", cefr.name());
        skills.set(skill, value);
    }

    @Transactional(readOnly = true)
    public PlacementResultResponse getResult(Long userId) {
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(userId)
                .orElseThrow(() -> ErrorCode.PLACEMENT_TEST_NOT_FOUND.toException());

        if (onboarding.getPlacementCefrLevel() == null) {
            throw ErrorCode.PLACEMENT_TEST_NOT_FOUND.toException();
        }

        List<PlacementTestAnswer> answers = Collections.emptyList();
        if (!Boolean.TRUE.equals(onboarding.getIsPlacementSkipped())) {
            PlacementTestSession session = sessionRepository
                    .findTopByStudentIdAndPurposeOrderByStartedAtDesc(userId, TestPurpose.PLACEMENT)
                    .orElseThrow(() -> ErrorCode.PLACEMENT_TEST_NOT_FOUND.toException());
            answers = answerRepository.findBySessionIdOrderByAnsweredAtAsc(session.getId());
        }

        SkillScores scores = SkillScores.builder()
                .vocab(onboarding.getPlacementVocabScore())
                .grammar(onboarding.getPlacementGrammarScore())
                .reading(onboarding.getPlacementReadingScore())
                .listening(onboarding.getPlacementListeningScore())
                .pronunciation(onboarding.getPlacementPronunciationScore())
                .build();

        Map<Skill, CefrLevel> skillCefrs = new EnumMap<>(Skill.class);
        skillCefrs.put(Skill.VOCABULARY, onboarding.getPlacementVocabCefr() != null
                ? onboarding.getPlacementVocabCefr() : onboarding.getPlacementCefrLevel());
        skillCefrs.put(Skill.GRAMMAR, onboarding.getPlacementGrammarCefr() != null
                ? onboarding.getPlacementGrammarCefr() : onboarding.getPlacementCefrLevel());
        skillCefrs.put(Skill.READING, onboarding.getPlacementReadingCefr() != null
                ? onboarding.getPlacementReadingCefr() : onboarding.getPlacementCefrLevel());
        skillCefrs.put(Skill.LISTENING, onboarding.getPlacementListeningCefr() != null
                ? onboarding.getPlacementListeningCefr() : onboarding.getPlacementCefrLevel());
        skillCefrs.put(Skill.PRONUNCIATION, onboarding.getPlacementPronunciationCefr() != null
                ? onboarding.getPlacementPronunciationCefr() : onboarding.getPlacementCefrLevel());

        return resultFactory.buildResponse(
                onboarding.getPlacementCefrLevel(),
                skillCefrs,
                scores,
                answers,
                onboarding.getRoadmapJson(),
                onboarding.getRoadmapJson() != null,
                Boolean.TRUE.equals(onboarding.getIsPlacementSkipped()));
    }

    public Skill getTargetSkill(int answeredCount) {
        return SKILL_BLUEPRINT[answeredCount % SKILL_BLUEPRINT.length];
    }

    public CefrLevel getSkillEstimate(PlacementTestSession session, Skill skill) {
        CefrLevel estimate = switch (skill) {
            case VOCABULARY -> session.getVocabCefrEstimate();
            case GRAMMAR -> session.getGrammarCefrEstimate();
            case READING -> session.getReadingCefrEstimate();
            case LISTENING -> session.getListeningCefrEstimate();
            case PRONUNCIATION -> session.getPronunciationCefrEstimate();
        };
        return estimate != null ? estimate : CefrLevel.A2;
    }

    public void setSkillEstimate(PlacementTestSession session, Skill skill, CefrLevel level) {
        switch (skill) {
            case VOCABULARY -> session.setVocabCefrEstimate(level);
            case GRAMMAR -> session.setGrammarCefrEstimate(level);
            case READING -> session.setReadingCefrEstimate(level);
            case LISTENING -> session.setListeningCefrEstimate(level);
            case PRONUNCIATION -> session.setPronunciationCefrEstimate(level);
        }
    }

    public Map<Skill, CefrLevel> getAllSkillEstimates(PlacementTestSession session) {
        Map<Skill, CefrLevel> map = new EnumMap<>(Skill.class);
        for (Skill s : SKILL_BLUEPRINT) {
            map.put(s, getSkillEstimate(session, s));
        }
        return map;
    }

    private Map<Skill, CefrLevel> getEvidenceBoundedSkillEstimates(
            PlacementTestSession session,
            List<PlacementTestAnswer> answers) {
        Map<Skill, CefrLevel> estimates = getAllSkillEstimates(session);
        Map<Skill, CefrLevel> hardestSeen = new EnumMap<>(Skill.class);
        for (PlacementTestAnswer answer : answers) {
            if (answer.getQuestion() == null
                    || answer.getQuestion().getSkill() == null
                    || answer.getQuestion().getCefrLevel() == null) {
                continue;
            }
            hardestSeen.merge(
                    answer.getQuestion().getSkill(),
                    answer.getQuestion().getCefrLevel(),
                    (left, right) -> left.ordinal() >= right.ordinal() ? left : right);
        }
        for (Skill skill : SKILL_BLUEPRINT) {
            CefrLevel evidenceCeiling = hardestSeen.get(skill);
            CefrLevel estimate = estimates.get(skill);
            if (evidenceCeiling != null && estimate.ordinal() > evidenceCeiling.ordinal()) {
                estimates.put(skill, evidenceCeiling);
            }
        }
        return estimates;
    }

    public void updateSkillCatState(PlacementTestSession session, Skill skill, boolean isCorrect) {
        CefrLevel[] levels = CefrLevel.values();
        CefrLevel current = getSkillEstimate(session, skill);
        int idx = current.ordinal();

        if (isCorrect) {
            if (idx < levels.length - 1) {
                setSkillEstimate(session, skill, levels[idx + 1]);
            }
            session.setCurrentWrongStreak(0);
        } else {
            if (idx > 0) {
                setSkillEstimate(session, skill, levels[idx - 1]);
            }
            session.setCurrentWrongStreak(session.getCurrentWrongStreak() + 1);
        }

        int answered = session.getCurrentQuestionIndex();
        double progress = (answered / (double) maxQuestions(session.getPurpose())) * 100.0;
        session.setProgressPercent(BigDecimal.valueOf(Math.min(progress, 100.0)));
    }

    public int maxQuestions(TestPurpose purpose) {
        return purpose == TestPurpose.FINAL ? finalTestMaxQuestions : maxPlacementQuestions;
    }

    private Question pickNextQuestion(PlacementTestSession session, Skill skill, CefrLevel level) {
        Optional<Question> candidate = session.getPurpose() == TestPurpose.FINAL
                ? questionRepository.findBestAvailableForStudent(
                        session.getId(), session.getStudent().getId(), skill.name(), level.ordinal())
                : questionRepository.findBestAvailableForPlacement(
                        session.getId(), skill.name(), level.ordinal());
        return candidate.orElseThrow(() -> {
            log.error("Exhausted all questions for skill {} in session {}", skill, session.getId());
            return ErrorCode.PLACEMENT_QUESTION_EXHAUSTED.toException();
        });
    }

    private PlacementTestSession requireSession(Long sessionId, Long userId, TestPurpose expectedPurpose) {
        PlacementTestSession session = sessionRepository.findByIdWithStudent(sessionId)
                .orElseThrow(() -> ErrorCode.PLACEMENT_TEST_NOT_FOUND.toException());
        requireOwnedSession(session, userId, expectedPurpose);
        return session;
    }

    private void requireOwnedSession(PlacementTestSession session, Long userId, TestPurpose expectedPurpose) {
        if (!session.getStudent().getId().equals(userId)) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }
        if (session.getPurpose() != expectedPurpose) {
            throw ErrorCode.PLACEMENT_TEST_NOT_FOUND.toException();
        }
    }

    private PlacementTestAnswer findReplayCandidate(
            Long sessionId,
            Long questionId,
            UUID submissionId,
            String requestHash,
            String submissionType) {
        List<PlacementTestAnswer> candidates = answerRepository.findReplayCandidates(
                sessionId, submissionId, questionId);

        for (PlacementTestAnswer answer : candidates) {
            if (submissionId.equals(answer.getSubmissionId())) {
                if (!answer.getQuestion().getId().equals(questionId)
                        || !Objects.equals(answer.getRequestHash(), requestHash)
                        || !Objects.equals(answer.getSubmissionType(), submissionType)) {
                    throw ErrorCode.IDEMPOTENCY_KEY_REUSED.toException();
                }
                return answer;
            }
        }

        for (PlacementTestAnswer answer : candidates) {
            if (answer.getQuestion().getId().equals(questionId)) {
                if (Objects.equals(answer.getRequestHash(), requestHash)
                        && Objects.equals(answer.getSubmissionType(), submissionType)) {
                    return answer;
                }
                throw ErrorCode.ANSWER_ALREADY_SUBMITTED.toException();
            }
        }
        return null;
    }

    private PlacementQuestionResponse replayAnswerResponse(
            PlacementTestSession session,
            Long userId,
            PlacementTestAnswer answer) {
        if (Boolean.TRUE.equals(session.getIsCompleted())) {
            return PlacementQuestionResponse.builder()
                    .sessionId(session.getId())
                    .submittedQuestionId(answer.getQuestion().getId())
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(getResult(userId))
                    .previousAnswerCorrect(answer.getIsCorrect())
                    .build();
        }

        Question next = questionRepository.findById(session.getCurrentQuestionId())
                .orElseThrow(() -> ErrorCode.SYSTEM_ERROR.toException());
        PlacementQuestionResponse response = buildQuestionResponse(
                session, session.getCurrentQuestionIndex(), next);
        response.setSubmittedQuestionId(answer.getQuestion().getId());
        response.setPreviousAnswerCorrect(answer.getIsCorrect());
        return response;
    }

    private PlacementPronunciationAnswerResponse replayPronunciationResponse(
            PlacementTestSession session,
            Long userId,
            PlacementTestAnswer answer) {
        PronunciationScoreResult score = pronunciationScoreFrom(answer);
        if (Boolean.TRUE.equals(session.getIsCompleted())) {
            return PlacementPronunciationAnswerResponse.builder()
                    .sessionId(session.getId())
                    .submittedQuestionId(answer.getQuestion().getId())
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(getResult(userId))
                    .pronunciationResult(score)
                    .build();
        }

        Question next = questionRepository.findById(session.getCurrentQuestionId())
                .orElseThrow(() -> ErrorCode.SYSTEM_ERROR.toException());
        PlacementQuestionResponse nextResponse = buildQuestionResponse(
                session, session.getCurrentQuestionIndex(), next);
        nextResponse.setSubmittedQuestionId(answer.getQuestion().getId());
        nextResponse.setPreviousAnswerCorrect(answer.getIsCorrect());
        return PlacementPronunciationAnswerResponse.builder()
                .sessionId(session.getId())
                .submittedQuestionId(answer.getQuestion().getId())
                .sessionStatus("IN_PROGRESS")
                .isTestCompleted(false)
                .pronunciationResult(score)
                .nextQuestion(nextResponse)
                .build();
    }

    private PronunciationScoreResult pronunciationScoreFrom(PlacementTestAnswer answer) {
        short overall = answer.getPronunciationOverallScore();
        String color = overall >= 80 ? "GREEN" : overall >= 60 ? "YELLOW" : "RED";
        String level = overall >= 80 ? "EXCELLENT" : overall >= 60 ? "GOOD" : "NEEDS_PRACTICE";
        return PronunciationScoreResult.builder()
                .word(answer.getQuestion().getCorrectAnswer())
                .overallScore(overall)
                .accuracyScore(answer.getPronunciationAccuracyScore())
                .fluencyScore(answer.getPronunciationFluencyScore())
                .completenessScore(answer.getPronunciationCompletenessScore())
                .scoreColor(color)
                .scoreLevel(level)
                .status("SCORED")
                .build();
    }

    private PlacementTestSession requireSessionForUpdate(Long sessionId, Long userId, TestPurpose expectedPurpose) {
        PlacementTestSession session = sessionRepository.findByIdWithStudentForUpdate(sessionId)
                .orElseThrow(() -> ErrorCode.PLACEMENT_TEST_NOT_FOUND.toException());
        requireOwnedSession(session, userId, expectedPurpose);
        return session;
    }

    private void ensureSessionCanAcceptAnswer(PlacementTestSession session) {
        if (Boolean.TRUE.equals(session.getIsCompleted())) {
            throw ErrorCode.PLACEMENT_TEST_ALREADY_COMPLETED.toException();
        }
        if (session.isExpired()) {
            throw ErrorCode.PLACEMENT_TEST_EXPIRED.toException();
        }
        if (session.getCurrentQuestionIndex() >= maxQuestions(session.getPurpose())) {
            throw ErrorCode.PLACEMENT_TEST_ALREADY_COMPLETED.toException();
        }
    }

    private void rejectAndCommitIfExpired(Long sessionId, Long userId, TestPurpose purpose) {
        if (expiryService.closeIfExpired(sessionId, userId, purpose)) {
            throw ErrorCode.PLACEMENT_TEST_EXPIRED.toException();
        }
    }

    private Question requireAssignedQuestion(
            PlacementTestSession session,
            Long submittedQuestionId,
            boolean pronunciationEndpoint) {

        if (session.getCurrentQuestionId() == null
                || !session.getCurrentQuestionId().equals(submittedQuestionId)) {
            log.warn("Rejected unassigned question: sessionId={}, expected={}, submitted={}",
                    session.getId(), session.getCurrentQuestionId(), submittedQuestionId);
            throw ErrorCode.PLACEMENT_QUESTION_MISMATCH.toException();
        }

        Question question = questionRepository.findById(submittedQuestionId)
                .orElseThrow(() -> ErrorCode.SYSTEM_ERROR.toException());
        Skill expectedSkill = getTargetSkill(session.getCurrentQuestionIndex());
        boolean isPronunciation = question.getQuestionType() == QuestionType.PRONUNCIATION;

        if (question.getSkill() != expectedSkill || isPronunciation != pronunciationEndpoint) {
            log.warn("Rejected question with invalid blueprint/type: sessionId={}, questionId={}, "
                            + "expectedSkill={}, actualSkill={}, type={}",
                    session.getId(), question.getId(), expectedSkill, question.getSkill(), question.getQuestionType());
            throw ErrorCode.PLACEMENT_QUESTION_MISMATCH.toException();
        }
        return question;
    }

    private Question advanceSessionAndAssignNext(
            PlacementTestSession session,
            Question answeredQuestion,
            boolean isCorrect) {

        int answeredCount = session.getCurrentQuestionIndex() + 1;
        session.setCurrentQuestionIndex(answeredCount);
        session.setLastActivityAt(LocalDateTime.now());
        updateSkillCatState(session, answeredQuestion.getSkill(), isCorrect);
        session.setCurrentQuestionId(null);

        int questionLimit = maxQuestions(session.getPurpose());
        if (answeredCount == questionLimit) {
            return null;
        }
        if (answeredCount > questionLimit) {
            throw ErrorCode.PLACEMENT_TEST_ALREADY_COMPLETED.toException();
        }

        Skill nextSkill = getTargetSkill(answeredCount);
        CefrLevel nextLevel = getSkillEstimate(session, nextSkill);
        Question next = pickNextQuestion(session, nextSkill, nextLevel);
        session.setCurrentQuestionId(next.getId());
        return next;
    }

    private boolean isLegacySession(PlacementTestSession session) {
        return session.getVocabCefrEstimate() == null
                && session.getGrammarCefrEstimate() == null
                && session.getReadingCefrEstimate() == null
                && session.getListeningCefrEstimate() == null
                && session.getPronunciationCefrEstimate() == null;
    }

    public void ensureQuestionBankCapacity(TestPurpose purpose) {
        Map<Skill, Long> activeBySkill = new EnumMap<>(Skill.class);
        for (Object[] row : questionRepository.countPlacementReadyGroupBySkill()) {
            activeBySkill.put((Skill) row[0], ((Number) row[1]).longValue());
        }

        int questionLimit = maxQuestions(purpose);
        int fullRounds = questionLimit / SKILL_BLUEPRINT.length;
        int remainder = questionLimit % SKILL_BLUEPRINT.length;
        for (int i = 0; i < SKILL_BLUEPRINT.length; i++) {
            Skill skill = SKILL_BLUEPRINT[i];
            long required = fullRounds + (i < remainder ? 1 : 0);
            long available = activeBySkill.getOrDefault(skill, 0L);
            if (available < required) {
                log.error("Insufficient active placement questions: skill={}, required={}, available={}",
                        skill, required, available);
                throw ErrorCode.PLACEMENT_QUESTION_EXHAUSTED.toException();
            }
        }
    }

    private PlacementQuestionResponse buildQuestionResponse(PlacementTestSession session, int answeredCount, Question q) {
        Long sessionId = session.getId();
        int totalQuestions = maxQuestions(session.getPurpose());
        Map<String, Object> content = questionContentMapper.toLearnerContent(q, sessionId);

        Map<String, Object> nextMap = new LinkedHashMap<>();
        nextMap.put("questionId", q.getId());
        nextMap.put("questionIndex", answeredCount + 1);
        nextMap.put("totalQuestions", totalQuestions);
        nextMap.put("cefrLevel", q.getCefrLevel().name());
        nextMap.put("skill", q.getSkill().name());
        nextMap.put("questionType", q.getQuestionType().name());
        nextMap.put("timeoutSeconds", q.getTimeoutSeconds());
        nextMap.put("content", content);

        return PlacementQuestionResponse.builder()
                .sessionId(sessionId)
                .sessionStatus("IN_PROGRESS")
                .questionId(q.getId())
                .questionIndex(answeredCount + 1)
                .totalQuestions(totalQuestions)
                .cefrLevel(q.getCefrLevel().name())
                .skill(q.getSkill().name())
                .questionType(q.getQuestionType().name())
                .timeoutSeconds(q.getTimeoutSeconds())
                .content(content)
                .nextQuestion(nextMap)
                .build();
    }

    private PlacementQuestionResponse startNewSession(Long userId) {
        // The user row is the aggregate lock for start/skip. Recheck state after acquiring it,
        // because another request may have created a session or completed placement meanwhile.
        com.example.english_app.entity.user.User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        Optional<StudentOnboarding> currentOnboarding = onboardingRepository.findByStudentId(userId);
        requireGoalSurvey(currentOnboarding.orElse(null));
        if (currentOnboarding.isPresent() && currentOnboarding.get().getPlacementCefrLevel() != null) {
            return PlacementQuestionResponse.builder()
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(getResult(userId))
                    .build();
        }

        Optional<PlacementTestSession> concurrentlyCreated =
                sessionRepository.findActiveByStudentIdAndPurposeForUpdate(userId, TestPurpose.PLACEMENT);
        if (concurrentlyCreated.isPresent()) {
            return getNextQuestion(concurrentlyCreated.get().getId(), userId);
        }

        ensureQuestionBankCapacity(TestPurpose.PLACEMENT);

        PlacementTestSession session = openSession(user, TestPurpose.PLACEMENT, null, Map.of());
        return getNextQuestion(session.getId(), userId);
    }

    public PlacementTestSession openSession(
            com.example.english_app.entity.user.User student,
            TestPurpose purpose,
            Integer roadmapVersion,
            Map<Skill, CefrLevel> startLevels) {
        LocalDateTime now = LocalDateTime.now();
        PlacementTestSession session = PlacementTestSession.builder()
                .student(student)
                .purpose(purpose)
                .roadmapVersion(roadmapVersion)
                .startedAt(now)
                .lastActivityAt(now)
                .build();
        startLevels.forEach((skill, level) -> setSkillEstimate(session, skill, level));
        return sessionRepository.save(session);
    }

    private void requireGoalSurvey(StudentOnboarding onboarding) {
        if (onboarding == null
                || onboarding.getGoalSurveyJson() == null
                || onboarding.getGoalSurveyJson().isBlank()) {
            throw ErrorCode.GOAL_SURVEY_REQUIRED.toException();
        }
    }
}
