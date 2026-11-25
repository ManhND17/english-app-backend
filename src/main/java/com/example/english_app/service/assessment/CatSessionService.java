package com.example.english_app.service.assessment;

import java.util.Set;
import java.util.HashSet;
import java.math.RoundingMode;
import java.math.BigDecimal;
import com.example.english_app.service.assessment.cat.BayesCat;
import com.example.english_app.dto.request.PlacementAnswerRequest;
import com.example.english_app.dto.response.PlacementPronunciationAnswerResponse;
import com.example.english_app.dto.response.PlacementQuestionResponse;
import com.example.english_app.dto.response.PlacementResultResponse;
import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.entity.question.Question;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.question.PlacementTestAnswerRepository;
import com.example.english_app.repository.question.PlacementTestSessionRepository;
import com.example.english_app.repository.question.QuestionRepository;
import com.example.english_app.service.onboarding.PlacementQuestionContentMapper;
import com.example.english_app.service.onboarding.PlacementSessionExpiryService;
import com.example.english_app.service.onboarding.PlacementSubmissionHasher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class CatSessionService {

    public interface SessionCompletionCallback {
        PlacementResultResponse complete(PlacementTestSession session, Long userId);

        PlacementResultResponse loadCompletedResult(Long userId);
    }

    @Value("${onboarding.placement.max-questions:20}")
    private int maxPlacementQuestions;

    @Value("${final-test.max-questions:25}")
    private int finalTestMaxQuestions;

    private final PlacementTestSessionRepository sessionRepository;
    private final PlacementTestAnswerRepository answerRepository;
    private final QuestionRepository questionRepository;
    private final PlacementQuestionContentMapper questionContentMapper;
    private final PlacementSessionExpiryService expiryService;
    private final CatScoreCalculator scoreCalculator;

    @Value("${assessment.cat.boundary-warn-mass:0.01}")
    private double boundaryWarnMass = 0.01;

    public int maxQuestions(TestPurpose purpose) {
        return purpose == TestPurpose.FINAL ? finalTestMaxQuestions : maxPlacementQuestions;
    }

    public boolean isLegacySession(PlacementTestSession session) {
        return scoreCalculator.isLegacySession(session);
    }

    public SessionScore scoreSession(PlacementTestSession session, List<PlacementTestAnswer> answers) {
        return scoreCalculator.scoreSession(session, answers);
    }

    public List<PlacementTestAnswer> getSessionAnswers(Long sessionId) {
        return answerRepository.findBySessionIdOrderByAnsweredAtAsc(sessionId);
    }

    public void ensureQuestionBankCapacity(TestPurpose purpose) {
        Map<Skill, Long> activeBySkill = new EnumMap<>(Skill.class);
        for (Object[] row : questionRepository.countPlacementReadyGroupBySkill()) {
            activeBySkill.put((Skill) row[0], ((Number) row[1]).longValue());
        }

        int questionLimit = maxQuestions(purpose);
        int blueprintLength = CatScoreCalculator.SKILL_BLUEPRINT.length;
        int fullRounds = questionLimit / blueprintLength;
        int remainder = questionLimit % blueprintLength;
        for (int i = 0; i < blueprintLength; i++) {
            Skill skill = CatScoreCalculator.SKILL_BLUEPRINT[i];
            long required = fullRounds + (i < remainder ? 1 : 0);
            long available = activeBySkill.getOrDefault(skill, 0L);
            if (available < required) {
                log.error("Insufficient active questions for {}: skill={}, required={}, available={}",
                        purpose, skill, required, available);
                throw ErrorCode.PLACEMENT_QUESTION_EXHAUSTED.toException();
            }
        }
    }

    public PlacementTestSession openSession(
            User student,
            TestPurpose purpose,
            Integer roadmapVersion,
            Map<Skill, CefrLevel> startLevels) {
        LocalDateTime now = LocalDateTime.now();
        String modelVersion = scoreCalculator.newSessionVersion();
        PlacementTestSession session = PlacementTestSession.builder()
                .student(student)
                .purpose(purpose)
                .roadmapVersion(roadmapVersion)
                .startedAt(now)
                .lastActivityAt(now)
                .modelVersion(modelVersion)
                .build();
        // The Bayesian model starts every skill from the same prior, so a final test is not pulled towards the
        // levels it is meant to check; start levels only steer the staircase.
        if (!scoreCalculator.isBayesian(session)) {
            startLevels.forEach((skill, level) -> scoreCalculator.setSkillEstimate(session, skill, level));
        }
        return sessionRepository.save(session);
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
                    .orElseThrow(ErrorCode.SYSTEM_ERROR::toException);
            return buildQuestionResponse(session, answeredCount, assigned);
        }

        Skill targetSkill = scoreCalculator.getTargetSkill(answeredCount);
        CefrLevel currentLevel = scoreCalculator.getSkillEstimate(session, targetSkill);
        Question next = pickNextQuestion(session, targetSkill, currentLevel, null, null);
        session.setCurrentQuestionId(next.getId());
        sessionRepository.save(session);

        return buildQuestionResponse(session, answeredCount, next);
    }

    public PlacementQuestionResponse submitAnswer(
            Long userId,
            PlacementAnswerRequest request,
            TestPurpose purpose,
            SessionCompletionCallback completionCallback) {
        if (request.getSubmissionId() == null) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        String requestHash = PlacementSubmissionHasher.answer(
                request.getSessionId(), request.getQuestionId(),
                request.getAnswerGiven(), request.getTimeSpentMs());

        rejectAndCommitIfExpired(request.getSessionId(), userId, purpose);
        PlacementTestSession session = requireSessionForUpdate(request.getSessionId(), userId, purpose);
        PlacementTestAnswer replay = findReplayCandidate(
                request.getSessionId(), request.getQuestionId(), request.getSubmissionId(),
                requestHash, "ANSWER");
        if (replay != null) {
            return replayAnswerResponse(session, userId, replay, completionCallback);
        }
        ensureSessionCanAcceptAnswer(session);

        Question question = requireAssignedQuestion(session, request.getQuestionId(), false);
        boolean isCorrect = question.getCorrectAnswer()
                .equalsIgnoreCase(request.getAnswerGiven() != null ? request.getAnswerGiven().trim() : "");
        Question next = advanceSessionAndAssignNext(session, question, isCorrect);

        answerRepository.save(PlacementTestAnswer.builder()
                .session(session)
                .question(question)
                .itemDifficulty(itemDifficulty(session, question))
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
            PlacementResultResponse result = completionCallback != null
                    ? completionCallback.complete(session, userId)
                    : null;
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
            String requestHash,
            TestPurpose purpose,
            SessionCompletionCallback completionCallback) {
        if (submissionId == null) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        PlacementTestSession session = requireSession(sessionId, userId, purpose);
        PlacementTestAnswer replay = findReplayCandidate(
                sessionId, questionId, submissionId, requestHash, "PRONUNCIATION");
        if (replay != null) {
            return new PronunciationSubmissionPreparation(
                    replay.getQuestion().getCorrectAnswer(),
                    replayPronunciationResponse(session, userId, replay, completionCallback));
        }
        rejectAndCommitIfExpired(sessionId, userId, purpose);
        ensureSessionCanAcceptAnswer(session);
        String referenceText = requireAssignedQuestion(session, questionId, true).getCorrectAnswer();
        return new PronunciationSubmissionPreparation(referenceText, null);
    }

    public PlacementPronunciationAnswerResponse recordPronunciationAssessment(
            Long userId,
            Long sessionId,
            Long questionId,
            UUID submissionId,
            String requestHash,
            PronunciationScoreResult pronunciationResult,
            TestPurpose purpose,
            SessionCompletionCallback completionCallback) {
        if (submissionId == null || requestHash == null) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        if (pronunciationResult == null
                || !"SCORED".equals(pronunciationResult.getStatus())
                || pronunciationResult.getOverallScore() == null) {
            throw ErrorCode.PRONUNCIATION_UNAVAILABLE.toException();
        }

        rejectAndCommitIfExpired(sessionId, userId, purpose);
        PlacementTestSession session = requireSessionForUpdate(sessionId, userId, purpose);
        PlacementTestAnswer replay = findReplayCandidate(
                sessionId, questionId, submissionId, requestHash, "PRONUNCIATION");
        if (replay != null) {
            return replayPronunciationResponse(session, userId, replay, completionCallback);
        }
        ensureSessionCanAcceptAnswer(session);

        Question question = requireAssignedQuestion(session, questionId, true);
        boolean isCorrect = pronunciationResult.getOverallScore() >= 60;
        Question next = advanceSessionAndAssignNext(session, question, isCorrect);

        answerRepository.save(PlacementTestAnswer.builder()
                .session(session)
                .question(question)
                .itemDifficulty(itemDifficulty(session, question))
                .answerGiven(question.getCorrectAnswer())
                .isCorrect(isCorrect)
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
            PlacementResultResponse result = completionCallback != null
                    ? completionCallback.complete(session, userId)
                    : null;
            return PlacementPronunciationAnswerResponse.builder()
                    .sessionId(sessionId)
                    .submittedQuestionId(questionId)
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(result)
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

    public PlacementTestSession requireSession(Long sessionId, Long userId, TestPurpose expectedPurpose) {
        PlacementTestSession session = sessionRepository.findByIdWithStudent(sessionId)
                .orElseThrow(ErrorCode.PLACEMENT_TEST_NOT_FOUND::toException);
        requireOwnedSession(session, userId, expectedPurpose);
        return session;
    }

    public PlacementTestSession requireSessionForUpdate(Long sessionId, Long userId, TestPurpose expectedPurpose) {
        PlacementTestSession session = sessionRepository.findByIdWithStudentForUpdate(sessionId)
                .orElseThrow(ErrorCode.PLACEMENT_TEST_NOT_FOUND::toException);
        requireOwnedSession(session, userId, expectedPurpose);
        return session;
    }

    public void rejectAndCommitIfExpired(Long sessionId, Long userId, TestPurpose purpose) {
        if (expiryService.closeIfExpired(sessionId, userId, purpose)) {
            throw ErrorCode.PLACEMENT_TEST_EXPIRED.toException();
        }
    }

    private void requireOwnedSession(PlacementTestSession session, Long userId, TestPurpose expectedPurpose) {
        if (!session.getStudent().getId().equals(userId)) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }
        if (session.getPurpose() != expectedPurpose) {
            throw ErrorCode.PLACEMENT_TEST_NOT_FOUND.toException();
        }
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
                .orElseThrow(ErrorCode.SYSTEM_ERROR::toException);
        Skill expectedSkill = scoreCalculator.getTargetSkill(session.getCurrentQuestionIndex());
        boolean isPronunciation = question.getQuestionType() == QuestionType.PRONUNCIATION;

        if (question.getSkill() != expectedSkill || isPronunciation != pronunciationEndpoint) {
            log.warn("Rejected question with invalid blueprint/type: sessionId={}, questionId={}, expectedSkill={}, actualSkill={}, type={}",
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
        int questionLimit = maxQuestions(session.getPurpose());
        session.setCurrentQuestionIndex(answeredCount);
        session.setLastActivityAt(LocalDateTime.now());
        if (scoreCalculator.isBayesian(session) && CatScoreCalculator.usesIrt(answeredQuestion.getSkill())) {
            double[] posterior = scoreCalculator.posterior(getSessionAnswers(session.getId()),
                    answeredQuestion.getSkill(), answeredQuestion, isCorrect);
            scoreCalculator.updateBayesianEstimate(session, answeredQuestion.getSkill(), posterior, isCorrect,
                    questionLimit);
        } else {
            scoreCalculator.updateSkillCatState(session, answeredQuestion.getSkill(), isCorrect, questionLimit);
        }
        session.setCurrentQuestionId(null);

        if (answeredCount == questionLimit) {
            return null;
        }
        if (answeredCount > questionLimit) {
            throw ErrorCode.PLACEMENT_TEST_ALREADY_COMPLETED.toException();
        }

        Skill nextSkill = scoreCalculator.getTargetSkill(answeredCount);
        CefrLevel nextLevel = scoreCalculator.getSkillEstimate(session, nextSkill);
        Question next = pickNextQuestion(session, nextSkill, nextLevel, answeredQuestion, isCorrect);
        session.setCurrentQuestionId(next.getId());
        return next;
    }

    /**
     * Bayesian sessions: the question of the skill that most reduces the expected posterior variance (MEPV), among
     * those not answered in the session; a final test prefers questions the student has never seen. Staircase
     * sessions: the closest CEFR level, as before. {@code pending} is the answer being saved in this request.
     */
    private Question pickNextQuestion(PlacementTestSession session, Skill skill, CefrLevel level,
                                      Question pending, Boolean pendingCorrect) {
        if (scoreCalculator.isBayesian(session) && CatScoreCalculator.usesIrt(skill)) {
            return pickByMepv(session, skill, pending, pendingCorrect);
        }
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

    private Question pickByMepv(PlacementTestSession session, Skill skill, Question pending, Boolean pendingCorrect) {
        List<Question> candidates = questionRepository.findCatCandidates(session.getId(), skill.name());
        if (pending != null) {
            candidates = candidates.stream().filter(question -> !question.getId().equals(pending.getId())).toList();
        }
        if (session.getPurpose() == TestPurpose.FINAL && !candidates.isEmpty()) {
            Set<Long> seen = new HashSet<>(questionRepository.findQuestionIdsAnsweredInOtherSessions(
                    session.getStudent().getId(), session.getId()));
            List<Question> unseen = candidates.stream().filter(question -> !seen.contains(question.getId())).toList();
            if (!unseen.isEmpty()) candidates = unseen;
        }
        double[] posterior = scoreCalculator.posterior(getSessionAnswers(session.getId()), skill, pending, pendingCorrect);
        BayesCat.Estimate estimate = scoreCalculator.cat().estimate(posterior);
        if (estimate.boundaryMass() > boundaryWarnMass) {
            log.warn("CAT posterior near the grid edge: sessionId={}, skill={}, mass={}",
                    session.getId(), skill, estimate.boundaryMass());
        }
        long sessionId = session.getId();
        return scoreCalculator.cat().choose(posterior, candidates, scoreCalculator::difficulty,
                        question -> Objects.hash(sessionId, question.getId()))
                .orElseThrow(() -> {
                    log.error("Exhausted all questions for skill {} in session {}", skill, session.getId());
                    return ErrorCode.PLACEMENT_QUESTION_EXHAUSTED.toException();
                });
    }

    /** The difficulty a Bayesian session scores this answer with; null for staircase sessions. */
    private BigDecimal itemDifficulty(PlacementTestSession session, Question question) {
        if (!scoreCalculator.isBayesian(session) || !CatScoreCalculator.usesIrt(question.getSkill())) return null;
        return BigDecimal.valueOf(scoreCalculator.difficulty(question)).setScale(2, RoundingMode.HALF_UP);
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
            PlacementTestAnswer answer,
            SessionCompletionCallback completionCallback) {
        if (Boolean.TRUE.equals(session.getIsCompleted())
                || session.getCurrentQuestionIndex() >= maxQuestions(session.getPurpose())) {
            PlacementResultResponse result = Boolean.TRUE.equals(session.getIsCompleted()) && completionCallback != null
                    ? completionCallback.loadCompletedResult(userId)
                    : null;
            return PlacementQuestionResponse.builder()
                    .sessionId(session.getId())
                    .submittedQuestionId(answer.getQuestion().getId())
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(result)
                    .previousAnswerCorrect(answer.getIsCorrect())
                    .build();
        }

        Question next = questionRepository.findById(session.getCurrentQuestionId())
                .orElseThrow(ErrorCode.SYSTEM_ERROR::toException);
        PlacementQuestionResponse response = buildQuestionResponse(
                session, session.getCurrentQuestionIndex(), next);
        response.setSubmittedQuestionId(answer.getQuestion().getId());
        response.setPreviousAnswerCorrect(answer.getIsCorrect());
        return response;
    }

    private PlacementPronunciationAnswerResponse replayPronunciationResponse(
            PlacementTestSession session,
            Long userId,
            PlacementTestAnswer answer,
            SessionCompletionCallback completionCallback) {
        PronunciationScoreResult score = pronunciationScoreFrom(answer);
        if (Boolean.TRUE.equals(session.getIsCompleted())
                || session.getCurrentQuestionIndex() >= maxQuestions(session.getPurpose())) {
            PlacementResultResponse result = Boolean.TRUE.equals(session.getIsCompleted()) && completionCallback != null
                    ? completionCallback.loadCompletedResult(userId)
                    : null;
            return PlacementPronunciationAnswerResponse.builder()
                    .sessionId(session.getId())
                    .submittedQuestionId(answer.getQuestion().getId())
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(result)
                    .pronunciationResult(score)
                    .build();
        }

        Question next = questionRepository.findById(session.getCurrentQuestionId())
                .orElseThrow(ErrorCode.SYSTEM_ERROR::toException);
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

    private PlacementQuestionResponse buildQuestionResponse(
            PlacementTestSession session,
            int answeredCount,
            Question q) {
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
}

