package com.example.english_app.service.onboarding;

import com.example.english_app.service.assessment.cat.AbilityJson;
import com.example.english_app.dto.request.PlacementAnswerRequest;
import com.example.english_app.dto.request.adaptive.LearningEventRequest;
import com.example.english_app.dto.response.PlacementPronunciationAnswerResponse;
import com.example.english_app.dto.response.PlacementQuestionResponse;
import com.example.english_app.dto.response.PlacementResultResponse;
import com.example.english_app.dto.response.PronunciationScoreResult;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearningEventSource;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.question.PlacementTestSessionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.event.LearningEventOutboxService;
import com.example.english_app.service.assessment.CatScoreCalculator;
import com.example.english_app.service.assessment.CatSessionService;
import com.example.english_app.service.assessment.CatSessionService.SessionCompletionCallback;
import com.example.english_app.service.assessment.PronunciationSubmissionPreparation;
import com.example.english_app.service.assessment.SessionScore;
import com.example.english_app.service.onboarding.PlacementResultFactory.SkillScores;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PlacementTestService {

    private final PlacementTestSessionRepository sessionRepository;
    private final OnboardingRepository onboardingRepository;
    private final UserRepository userRepository;
    private final PlacementResultFactory resultFactory;
    private final RoadmapJobService roadmapJobService;
    private final LearningEventOutboxService learningEventOutboxService;
    private final ObjectMapper objectMapper;
    private final CatSessionService catSessionService;

    private final SessionCompletionCallback completionCallback = new SessionCompletionCallback() {
        @Override
        public PlacementResultResponse complete(PlacementTestSession session, Long userId) {
            return completeTestInternal(session, userId);
        }

        @Override
        public PlacementResultResponse loadCompletedResult(Long userId) {
            return getResult(userId);
        }
    };

    public PlacementQuestionResponse startTest(Long userId) {
        Optional<StudentOnboarding> existingOnboarding = onboardingRepository.findByStudentId(userId);
        requireGoalSurvey(existingOnboarding.orElse(null));
        if (existingOnboarding.isPresent() && existingOnboarding.get().getPlacementCefrLevel() != null) {
            return PlacementQuestionResponse.builder()
                    .sessionStatus("COMPLETED")
                    .isTestCompleted(true)
                    .placementResult(getResult(userId))
                    .nextQuestion(null)
                    .build();
        }

        Optional<PlacementTestSession> existing = sessionRepository
                .findTopByStudentIdAndPurposeAndIsCompletedFalseOrderByStartedAtDesc(userId, TestPurpose.PLACEMENT);

        if (existing.isPresent()) {
            PlacementTestSession session = existing.get();
            if (catSessionService.isLegacySession(session)) {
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
        // Serialize repeated skip requests and lock the active attempt so skip cannot race the 20th answer.
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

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

        log.info("Placement test skipped for user {}. Assigned default CEFR: A1 with baseline scores: {}",
                userId, baselineScore);

        SkillScores scores = SkillScores.builder()
                .vocab(baselineScore)
                .grammar(baselineScore)
                .reading(baselineScore)
                .listening(baselineScore)
                .pronunciation(baselineScore)
                .build();

        Map<Skill, CefrLevel> skillCefrs = new EnumMap<>(Skill.class);
        for (Skill skill : CatScoreCalculator.SKILL_BLUEPRINT) {
            skillCefrs.put(skill, CefrLevel.A1);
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
        return catSessionService.getNextQuestion(sessionId, userId, TestPurpose.PLACEMENT);
    }

    public PlacementQuestionResponse submitAnswer(Long userId, PlacementAnswerRequest request) {
        return catSessionService.submitAnswer(userId, request, TestPurpose.PLACEMENT, completionCallback);
    }

    @Transactional(readOnly = true)
    public PronunciationSubmissionPreparation preparePronunciationSubmission(
            Long userId,
            Long sessionId,
            Long questionId,
            UUID submissionId,
            String requestHash) {
        return catSessionService.preparePronunciationSubmission(
                userId, sessionId, questionId, submissionId, requestHash,
                TestPurpose.PLACEMENT, completionCallback);
    }

    public PlacementPronunciationAnswerResponse recordPronunciationAssessment(
            Long userId,
            Long sessionId,
            Long questionId,
            UUID submissionId,
            String requestHash,
            PronunciationScoreResult pronunciationResult) {
        return catSessionService.recordPronunciationAssessment(
                userId, sessionId, questionId, submissionId, requestHash, pronunciationResult,
                TestPurpose.PLACEMENT, completionCallback);
    }

    public PlacementResultResponse completeTest(Long sessionId, Long userId) {
        catSessionService.rejectAndCommitIfExpired(sessionId, userId, TestPurpose.PLACEMENT);
        PlacementTestSession session = catSessionService.requireSessionForUpdate(
                sessionId, userId, TestPurpose.PLACEMENT);

        if (Boolean.TRUE.equals(session.getIsCompleted())) {
            return getResult(userId);
        }

        return completeTestInternal(session, userId);
    }

    @Transactional(readOnly = true)
    public PlacementResultResponse getResult(Long userId) {
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(userId)
                .orElseThrow(ErrorCode.PLACEMENT_TEST_NOT_FOUND::toException);

        if (onboarding.getPlacementCefrLevel() == null) {
            throw ErrorCode.PLACEMENT_TEST_NOT_FOUND.toException();
        }

        List<PlacementTestAnswer> answers = Collections.emptyList();
        Map<Skill, CatScoreCalculator.AbilityEstimate> abilities = Map.of();
        String modelVersion = null;
        if (!Boolean.TRUE.equals(onboarding.getIsPlacementSkipped())) {
            PlacementTestSession session = sessionRepository
                    .findTopByStudentIdAndPurposeOrderByStartedAtDesc(userId, TestPurpose.PLACEMENT)
                    .orElseThrow(ErrorCode.PLACEMENT_TEST_NOT_FOUND::toException);
            answers = catSessionService.getSessionAnswers(session.getId());
            abilities = AbilityJson.fromJson(session.getSkillEstimates());
            modelVersion = session.getModelVersion();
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
                Boolean.TRUE.equals(onboarding.getIsPlacementSkipped()),
                abilities,
                modelVersion);
    }

    private PlacementResultResponse completeTestInternal(PlacementTestSession session, Long userId) {
        List<PlacementTestAnswer> answers = catSessionService.getSessionAnswers(session.getId());
        int questionLimit = catSessionService.maxQuestions(session.getPurpose());
        if (answers.size() != questionLimit || session.getCurrentQuestionIndex() != questionLimit) {
            log.warn("Rejected early placement completion: sessionId={}, persistedAnswers={}, index={}, expected={}",
                    session.getId(), answers.size(), session.getCurrentQuestionIndex(), questionLimit);
            throw ErrorCode.PLACEMENT_TEST_INCOMPLETE.toException();
        }

        // Never publish a placement result or roadmap without its goal snapshot.
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(userId)
                .orElseThrow(ErrorCode.GOAL_SURVEY_REQUIRED::toException);
        requireGoalSurvey(onboarding);

        SessionScore result = catSessionService.scoreSession(session, answers);
        session.setIsCompleted(true);
        session.setCurrentQuestionId(null);
        if (!result.abilities().isEmpty()) {
            session.setSkillEstimates(AbilityJson.toJson(objectMapper, result.abilities()));
        }
        sessionRepository.save(session);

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
        publishPlacementCompleted(onboarding, session.getId(), result.abilities(), pronunciationAnswers(answers));

        log.info("Placement test completed for user {}. Overall CEFR: {}, Skill CEFRs: {}",
                userId, finalLevel, skillCefrs);

        return resultFactory.buildResponse(finalLevel, skillCefrs, scores, answers, null, false, false,
                result.abilities(), result.modelVersion());
    }

    private static int pronunciationAnswers(List<PlacementTestAnswer> answers) {
        return (int) answers.stream()
                .filter(answer -> answer.getQuestion() != null && answer.getQuestion().getSkill() == Skill.PRONUNCIATION)
                .count();
    }

    private PlacementQuestionResponse startNewSession(Long userId) {
        // Lock the user row and recheck state so concurrent /start or /skip requests cannot open two sessions.
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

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

        catSessionService.ensureQuestionBankCapacity(TestPurpose.PLACEMENT);

        PlacementTestSession session = catSessionService.openSession(user, TestPurpose.PLACEMENT, null, Map.of());
        return getNextQuestion(session.getId(), userId);
    }

    private void queueRoadmapGeneration(StudentOnboarding onboarding, Long userId, CefrLevel level) {
        roadmapJobService.requestNewVersion(onboarding, userId, level);
    }

    private void publishPlacementCompleted(StudentOnboarding onboarding, Long sessionId) {
        publishPlacementCompleted(onboarding, sessionId, Map.of(), 0);
    }

    /** Bayesian sessions add each skill's ability, SD and answer count, so the learner model can start from them. */
    private void publishPlacementCompleted(StudentOnboarding onboarding, Long sessionId,
                                           Map<Skill, CatScoreCalculator.AbilityEstimate> abilities,
                                           int pronunciationAnswers) {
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

        abilities.forEach((skill, estimate) -> {
            if (skills.get(skill.name()) instanceof ObjectNode node) AbilityJson.putInto(node, estimate);
        });
        if (pronunciationAnswers > 0 && skills.get("PRONUNCIATION") instanceof ObjectNode node) {
            node.put("answered", pronunciationAnswers);
        }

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

    private void addPlacementSkill(ObjectNode skills, String skill, Short score, CefrLevel cefr) {
        if (score == null) {
            return;
        }
        ObjectNode value = objectMapper.createObjectNode().put("score", score);
        if (cefr != null) {
            value.put("cefr", cefr.name());
        }
        skills.set(skill, value);
    }

    private void requireGoalSurvey(StudentOnboarding onboarding) {
        if (onboarding == null
                || onboarding.getGoalSurveyJson() == null
                || onboarding.getGoalSurveyJson().isBlank()) {
            throw ErrorCode.GOAL_SURVEY_REQUIRED.toException();
        }
    }
}
