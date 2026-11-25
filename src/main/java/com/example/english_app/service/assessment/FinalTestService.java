package com.example.english_app.service.assessment;

import com.example.english_app.service.assessment.cat.AbilityJson;
import com.example.english_app.config.AdaptiveAssessmentProperties;
import com.example.english_app.dto.request.PlacementAnswerRequest;
import com.example.english_app.dto.request.adaptive.LearningEventRequest;
import com.example.english_app.dto.response.PlacementQuestionResponse;
import com.example.english_app.dto.response.assessment.FinalTestCompleteResponse;
import com.example.english_app.dto.response.assessment.FinalTestEligibilityResponse;
import com.example.english_app.dto.response.assessment.FinalTestIneligibleReason;
import com.example.english_app.dto.response.assessment.FinalTestSkipResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventSource;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.RoadmapGenerationStatus;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
import com.example.english_app.entity.onboarding.PlacementTestAnswer;
import com.example.english_app.entity.onboarding.PlacementTestSession;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.adaptive.LearningEventRepository;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.question.PlacementTestSessionRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.event.LearningEventOutboxService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class FinalTestService {

    private final UserRepository userRepository;
    private final OnboardingRepository onboardingRepository;
    private final LearningEventRepository learningEventRepository;
    private final CourseAssessmentRepository courseAssessmentRepository;
    private final PlacementTestSessionRepository sessionRepository;
    private final LearnerProfileRepository learnerProfileRepository;
    private final LearnerSkillStateRepository learnerSkillStateRepository;
    private final CatSessionService catSessionService;
    private final FinalAssessmentService finalAssessmentService;
    private final LearningEventOutboxService learningEventOutboxService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public FinalTestEligibilityResponse eligibility(Long userId) {
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(userId).orElse(null);
        FinalTestIneligibleReason reason = evaluateIneligibleReason(userId, onboarding);
        Integer roadmapVersion = hasPlacementResult(onboarding)
                ? onboarding.getRoadmapGenerationVersion()
                : null;
        Long activeSessionId = reason == null
                ? findActiveNonExpiredSessionId(userId, roadmapVersion)
                : null;
        Long latestReportId = courseAssessmentRepository.findByStudentIdOrderByCreatedAtDesc(userId)
                .stream()
                .findFirst()
                .map(CourseAssessment::getId)
                .orElse(null);

        return FinalTestEligibilityResponse.builder()
                .eligible(reason == null)
                .reason(reason != null ? reason.name() : null)
                .roadmapVersion(roadmapVersion)
                .activeSessionId(activeSessionId)
                .latestReportId(latestReportId)
                .build();
    }

    public PlacementQuestionResponse start(Long userId) {
        // Lock the user row so concurrent /start calls cannot both pass eligibility and open two sessions.
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

        StudentOnboarding onboarding = onboardingRepository.findByStudentId(userId).orElse(null);
        requireEligible(userId, onboarding);

        int roadmapVersion = onboarding.getRoadmapGenerationVersion();
        Optional<PlacementTestSession> active = sessionRepository
                .findActiveByStudentIdAndPurposeForUpdate(userId, TestPurpose.FINAL);
        if (active.isPresent()) {
            PlacementTestSession existing = active.get();
            if (!existing.isExpired() && Objects.equals(existing.getRoadmapVersion(), roadmapVersion)) {
                return catSessionService.getNextQuestion(existing.getId(), userId, TestPurpose.FINAL);
            }
            existing.setIsCompleted(true);
            existing.setCurrentQuestionId(null);
            // Flush closure before inserting a new row under uidx_placement_sessions_one_active_per_purpose.
            sessionRepository.saveAndFlush(existing);
        }

        catSessionService.ensureQuestionBankCapacity(TestPurpose.FINAL);
        Map<Skill, CefrLevel> startLevels = resolveStartLevels(userId);
        PlacementTestSession session = catSessionService.openSession(
                user, TestPurpose.FINAL, roadmapVersion, startLevels);
        return catSessionService.getNextQuestion(session.getId(), userId, TestPurpose.FINAL);
    }

    public PlacementQuestionResponse nextQuestion(Long sessionId, Long userId) {
        return catSessionService.getNextQuestion(sessionId, userId, TestPurpose.FINAL);
    }

    public PlacementQuestionResponse submitAnswer(Long userId, PlacementAnswerRequest request) {
        return catSessionService.submitAnswer(userId, request, TestPurpose.FINAL, null);
    }

    public FinalTestCompleteResponse complete(Long sessionId, Long userId) {
        catSessionService.rejectAndCommitIfExpired(sessionId, userId, TestPurpose.FINAL);
        PlacementTestSession session = catSessionService.requireSessionForUpdate(sessionId, userId, TestPurpose.FINAL);
        int roadmapVersion = requireSessionRoadmapVersion(session);

        if (courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(userId, roadmapVersion)) {
            throw ErrorCode.FINAL_TEST_ALREADY_TAKEN.toException();
        }
        if (Boolean.TRUE.equals(session.getIsCompleted()) || session.isExpired()) {
            throw ErrorCode.PLACEMENT_TEST_EXPIRED.toException();
        }

        List<PlacementTestAnswer> answers = catSessionService.getSessionAnswers(session.getId());
        int questionLimit = catSessionService.maxQuestions(TestPurpose.FINAL);
        if (answers.size() != questionLimit || session.getCurrentQuestionIndex() != questionLimit) {
            log.warn("Rejected early final test completion: sessionId={}, persistedAnswers={}, index={}, expected={}",
                    session.getId(), answers.size(), session.getCurrentQuestionIndex(), questionLimit);
            throw ErrorCode.PLACEMENT_TEST_INCOMPLETE.toException();
        }

        SessionScore score = catSessionService.scoreSession(session, answers);
        session.setIsCompleted(true);
        session.setCurrentQuestionId(null);
        if (!score.abilities().isEmpty()) {
            session.setSkillEstimates(AbilityJson.toJson(objectMapper, score.abilities()));
        }
        sessionRepository.save(session);

        CourseAssessment assessment = savePendingAssessment(userId, roadmapVersion, session.getId(), score);
        publishFinalTestCompleted(userId, roadmapVersion, session.getId(), assessment, score,
                (int) answers.stream().filter(answer -> answer.getQuestion() != null
                        && answer.getQuestion().getSkill() == Skill.PRONUNCIATION).count());

        List<FinalTestCompleteResponse.SkillResult> skillResults = new ArrayList<>(Skill.values().length);
        for (Skill skill : Skill.values()) {
            CatScoreCalculator.AbilityEstimate ability = score.ability(skill);
            skillResults.add(FinalTestCompleteResponse.SkillResult.builder()
                    .skill(skill.name())
                    .cefr(score.skillCefrs().get(skill).name())
                    .score(score.score(skill))
                    .ability(ability == null ? null : Math.round(ability.ability() * 10) / 10.0)
                    .posteriorSd(ability == null ? null : Math.round(ability.sd() * 10) / 10.0)
                    .build());
        }

        return FinalTestCompleteResponse.builder()
                .assessmentId(assessment.getId())
                .overallCefr(score.overall().name())
                .skills(skillResults)
                .assessmentModel(score.modelVersion() == null ? AdaptiveAssessmentProperties.STAIRCASE_VERSION
                        : score.modelVersion())
                .build();
    }

    public FinalTestSkipResponse skip(Long userId) {
        // Lock the user row so concurrent /start, /complete, or /skip calls serialize per student.
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

        StudentOnboarding onboarding = onboardingRepository.findByStudentId(userId).orElse(null);
        requireEligible(userId, onboarding);

        int roadmapVersion = onboarding.getRoadmapGenerationVersion();
        sessionRepository.findActiveByStudentIdAndPurposeForUpdate(userId, TestPurpose.FINAL)
                .ifPresent(active -> {
                    active.setIsCompleted(true);
                    active.setCurrentQuestionId(null);
                    sessionRepository.saveAndFlush(active);
                });

        CefrLevel currentLevel = learnerProfileRepository.findById(userId)
                .map(LearnerProfile::getCefrLevel)
                .filter(Objects::nonNull)
                .orElse(onboarding.getPlacementCefrLevel());

        CourseAssessment assessment = saveSkippedAssessment(userId, roadmapVersion, currentLevel);
        return FinalTestSkipResponse.builder()
                .assessmentId(assessment.getId())
                .build();
    }

    public Map<Skill, CefrLevel> resolveStartLevels(Long userId) {
        CefrLevel fallbackLevel = learnerProfileRepository.findById(userId)
                .map(LearnerProfile::getCefrLevel)
                .orElse(CefrLevel.A2);

        Map<LearnerSkill, CefrLevel> stateLevels = new EnumMap<>(LearnerSkill.class);
        for (LearnerSkillState state : learnerSkillStateRepository.findByStudentIdOrderBySkillAsc(userId)) {
            if (state.getSkill() != null && state.getCefrLevel() != null) {
                stateLevels.put(state.getSkill(), state.getCefrLevel());
            }
        }

        Map<Skill, CefrLevel> startLevels = new EnumMap<>(Skill.class);
        for (Skill skill : Skill.values()) {
            LearnerSkill learnerSkill = LearnerSkill.valueOf(skill.name());
            startLevels.put(skill, stateLevels.getOrDefault(learnerSkill, fallbackLevel));
        }
        return startLevels;
    }

    private void requireEligible(Long userId, StudentOnboarding onboarding) {
        FinalTestIneligibleReason reason = evaluateIneligibleReason(userId, onboarding);
        if (reason == FinalTestIneligibleReason.ALREADY_TAKEN) {
            throw ErrorCode.FINAL_TEST_ALREADY_TAKEN.toException();
        }
        if (reason != null) {
            throw ErrorCode.FINAL_TEST_NOT_ELIGIBLE.toException(Map.of("reason", reason.name()));
        }
    }

    private FinalTestIneligibleReason evaluateIneligibleReason(Long userId, StudentOnboarding onboarding) {
        if (!hasPlacementResult(onboarding)) {
            return FinalTestIneligibleReason.NO_PLACEMENT;
        }
        RoadmapGenerationStatus status = onboarding.getRoadmapStatus();
        if (status == RoadmapGenerationStatus.PENDING || status == RoadmapGenerationStatus.PROCESSING) {
            return FinalTestIneligibleReason.ROADMAP_GENERATING;
        }
        int version = onboarding.getRoadmapGenerationVersion() != null
                ? onboarding.getRoadmapGenerationVersion()
                : 0;
        String roadmapCompletedRef = userId + ":" + version + ":ALL";
        if (!learningEventRepository.existsByStudentIdAndEventTypeAndSourceReference(
                userId, LearningEventType.ROADMAP_COMPLETED, roadmapCompletedRef)) {
            return FinalTestIneligibleReason.ROADMAP_NOT_COMPLETED;
        }
        if (courseAssessmentRepository.existsByStudentIdAndRoadmapVersion(userId, version)) {
            return FinalTestIneligibleReason.ALREADY_TAKEN;
        }
        return null;
    }

    private boolean hasPlacementResult(StudentOnboarding onboarding) {
        return onboarding != null && onboarding.getPlacementCefrLevel() != null;
    }

    private Long findActiveNonExpiredSessionId(Long userId, Integer roadmapVersion) {
        return sessionRepository
                .findTopByStudentIdAndPurposeAndIsCompletedFalseOrderByStartedAtDesc(userId, TestPurpose.FINAL)
                .filter(session -> !session.isExpired())
                .filter(session -> Objects.equals(session.getRoadmapVersion(), roadmapVersion))
                .map(PlacementTestSession::getId)
                .orElse(null);
    }

    private int requireSessionRoadmapVersion(PlacementTestSession session) {
        if (session.getRoadmapVersion() == null) {
            throw ErrorCode.SYSTEM_ERROR.toException();
        }
        return session.getRoadmapVersion();
    }

    private CourseAssessment savePendingAssessment(
            Long userId,
            int roadmapVersion,
            Long sessionId,
            SessionScore score) {
        try {
            return finalAssessmentService.createPending(userId, roadmapVersion, sessionId, score);
        } catch (DataIntegrityViolationException ex) {
            throw ErrorCode.FINAL_TEST_ALREADY_TAKEN.toException();
        }
    }

    private CourseAssessment saveSkippedAssessment(Long userId, int roadmapVersion, CefrLevel currentLevel) {
        try {
            return finalAssessmentService.createSkipped(userId, roadmapVersion, currentLevel);
        } catch (DataIntegrityViolationException ex) {
            throw ErrorCode.FINAL_TEST_ALREADY_TAKEN.toException();
        }
    }

    private void publishFinalTestCompleted(
            Long userId,
            int roadmapVersion,
            Long sessionId,
            CourseAssessment assessment,
            SessionScore score,
            int pronunciationAnswers) {
        ObjectNode skills = objectMapper.createObjectNode();
        for (Skill skill : Skill.values()) {
            ObjectNode value = objectMapper.createObjectNode().put("score", score.score(skill));
            CefrLevel cefr = score.skillCefrs().get(skill);
            if (cefr != null) {
                value.put("cefr", cefr.name());
            }
            if (score.ability(skill) != null) {
                AbilityJson.putInto(value, score.ability(skill));
            } else if (skill == Skill.PRONUNCIATION && pronunciationAnswers > 0) {
                value.put("answered", pronunciationAnswers);
            }
            skills.set(skill.name(), value);
        }

        ObjectNode payload = objectMapper.createObjectNode()
                .put("overallCefr", score.overall().name())
                .put("skipped", false)
                .put("assessmentId", assessment.getId())
                .put("roadmapVersion", roadmapVersion);
        payload.set("skills", skills);

        LocalDateTime occurredAt = assessment.getCompletedAt() != null
                ? assessment.getCompletedAt()
                : LocalDateTime.now();

        learningEventOutboxService.saveOutbox(LearningEventRequest.builder()
                .studentId(userId)
                .eventType(LearningEventType.FINAL_TEST_COMPLETED)
                .source(LearningEventSource.PLACEMENT_SESSION)
                .sourceReference("FINAL_TEST:" + roadmapVersion)
                .entityType("PLACEMENT_SESSION")
                .entityId(sessionId)
                .schemaVersion((short) 1)
                .occurredAt(occurredAt)
                .payload(payload)
                .build());
    }
}
