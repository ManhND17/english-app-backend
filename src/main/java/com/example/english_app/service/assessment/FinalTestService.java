package com.example.english_app.service.assessment;

import com.example.english_app.dto.response.PlacementQuestionResponse;
import com.example.english_app.dto.response.assessment.FinalTestEligibilityResponse;
import com.example.english_app.dto.response.assessment.FinalTestIneligibleReason;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.RoadmapGenerationStatus;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.enums.TestPurpose;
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
import com.example.english_app.service.onboarding.PlacementTestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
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
    private final PlacementTestService placementTestService;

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
        FinalTestIneligibleReason reason = evaluateIneligibleReason(userId, onboarding);
        if (reason == FinalTestIneligibleReason.ALREADY_TAKEN) {
            throw ErrorCode.FINAL_TEST_ALREADY_TAKEN.toException();
        }
        if (reason != null) {
            throw ErrorCode.FINAL_TEST_NOT_ELIGIBLE.toException(Map.of("reason", reason.name()));
        }

        int roadmapVersion = onboarding.getRoadmapGenerationVersion();
        Optional<PlacementTestSession> active = sessionRepository
                .findActiveByStudentIdAndPurposeForUpdate(userId, TestPurpose.FINAL);
        if (active.isPresent()) {
            PlacementTestSession existing = active.get();
            if (!existing.isExpired() && Objects.equals(existing.getRoadmapVersion(), roadmapVersion)) {
                return placementTestService.getNextQuestion(existing.getId(), userId, TestPurpose.FINAL);
            }
            existing.setIsCompleted(true);
            existing.setCurrentQuestionId(null);
            // Flush closure before inserting a new row under uidx_placement_sessions_one_active_per_purpose.
            sessionRepository.saveAndFlush(existing);
        }

        placementTestService.ensureQuestionBankCapacity(TestPurpose.FINAL);
        Map<Skill, CefrLevel> startLevels = resolveStartLevels(userId);
        PlacementTestSession session = placementTestService.openSession(
                user, TestPurpose.FINAL, roadmapVersion, startLevels);
        return placementTestService.getNextQuestion(session.getId(), userId, TestPurpose.FINAL);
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
}

