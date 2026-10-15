package com.example.english_app.service.adaptive.milestone;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.adaptive.AchievedMilestoneResponse;
import com.example.english_app.dto.response.adaptive.MilestonesResponse;
import com.example.english_app.dto.response.adaptive.UpcomingMilestoneResponse;
import com.example.english_app.entity.adaptive.LearnerMilestone;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.LearnerSkillState;
import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.enums.LearnerEvidenceSource;
import com.example.english_app.entity.enums.MilestoneType;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.entity.gamification.StudentStat;
import com.example.english_app.repository.adaptive.LearnerMilestoneRepository;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.progress.CurrentRoadmapReader;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MilestoneProgressService {

    private static final TypeReference<Map<String, Object>> PAYLOAD_TYPE = new TypeReference<>() { };

    private final LearnerMilestoneRepository milestoneRepository;
    private final LearnerProfileService profileService;
    private final LearnerSkillStateRepository skillRepository;
    private final StudentStatRepository statRepository;
    private final CurrentRoadmapReader roadmapReader;
    private final RoadmapModuleProgressRepository roadmapProgressRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public MilestonesResponse milestones(Long studentId) {
        LearnerProfile profile = profileService.ensureProfile(studentId);
        List<LearnerMilestone> all = milestoneRepository
                .findByStudentIdOrderByAchievedAtDescIdDesc(studentId);
        List<AchievedMilestoneResponse> achieved = all.stream()
                .limit(100)
                .map(this::toResponse)
                .toList();
        return new MilestonesResponse(achieved, upcoming(
                studentId,
                profile,
                identities(all),
                skillRepository.findByStudentIdOrderBySkillAsc(studentId),
                statRepository.findByStudentId(studentId).orElse(null),
                roadmapReader.read(studentId)));
    }

    /**
     * Closest incomplete milestone for F6. The caller supplies state it already loaded, avoiding four repeated
     * queries on the high-traffic progress-summary endpoint.
     */
    @Transactional
    public Optional<UpcomingMilestoneResponse> next(
            Long studentId,
            LearnerProfile profile,
            List<LearnerSkillState> practisedSkills,
            StudentStat stat,
            Optional<CurrentRoadmapReader.Position> roadmapPosition) {
        List<UpcomingMilestoneResponse> upcoming = upcoming(
                studentId,
                profile,
                identities(milestoneRepository.findByStudentIdOrderByAchievedAtDescIdDesc(studentId)),
                practisedSkills,
                stat,
                roadmapPosition);
        return upcoming.stream().max(Comparator
                .comparing(UpcomingMilestoneResponse::progressPercent)
                .thenComparingInt(this::upcomingTieBreakPriority));
    }

    private List<UpcomingMilestoneResponse> upcoming(
            Long studentId,
            LearnerProfile profile,
            Set<String> achieved,
            List<LearnerSkillState> skillStates,
            StudentStat stat,
            Optional<CurrentRoadmapReader.Position> roadmapPosition) {
        List<UpcomingMilestoneResponse> result = new ArrayList<>();
        int currentStreak = activeStreak(stat);
        firstMissing(MilestoneType.STREAK, MilestoneCatalog.STREAK_THRESHOLDS, achieved)
                .ifPresent(target -> result.add(upcoming(
                        MilestoneType.STREAK, Integer.toString(target), currentStreak, target)));

        int activities = profile.getTotalActivities() == null ? 0 : profile.getTotalActivities();
        firstMissing(MilestoneType.ACTIVITY_COUNT, MilestoneCatalog.ACTIVITY_THRESHOLDS, achieved)
                .ifPresent(target -> result.add(upcoming(
                        MilestoneType.ACTIVITY_COUNT, Integer.toString(target), activities, target)));

        closestSkill(skillStates, achieved).ifPresent(result::add);
        currentRoadmapWeek(studentId, roadmapPosition, achieved).ifPresent(result::add);
        return List.copyOf(result);
    }

    private Optional<UpcomingMilestoneResponse> closestSkill(
            List<LearnerSkillState> skillStates,
            Set<String> achieved) {
        return skillStates.stream()
                .filter(state -> state.getSource() == LearnerEvidenceSource.PRACTICE && state.getMastery() != null)
                .map(state -> nextSkill(state, achieved))
                .flatMap(Optional::stream)
                .max(Comparator.comparing(UpcomingMilestoneResponse::progressPercent)
                        .thenComparing(UpcomingMilestoneResponse::key, Comparator.reverseOrder()));
    }

    private Optional<UpcomingMilestoneResponse> nextSkill(
            LearnerSkillState state,
            Set<String> achieved) {
        for (int target : MilestoneCatalog.SKILL_THRESHOLDS) {
            String key = state.getSkill().name() + ":" + target;
            if (!achieved.contains(identity(MilestoneType.SKILL_MASTERY, key))) {
                return Optional.of(upcoming(
                        MilestoneType.SKILL_MASTERY, key, state.getMastery(), BigDecimal.valueOf(target)));
            }
        }
        return Optional.empty();
    }

    private Optional<UpcomingMilestoneResponse> currentRoadmapWeek(
            Long studentId,
            Optional<CurrentRoadmapReader.Position> roadmapPosition,
            Set<String> achieved) {
        return roadmapPosition.flatMap(position -> {
            if (position.week() == null) return Optional.empty();
            String key = position.roadmapVersion() + ":" + position.week();
            if (achieved.contains(identity(MilestoneType.ROADMAP_WEEK, key))) return Optional.empty();
            List<RoadmapModuleProgress> weekModules = roadmapProgressRepository
                    .findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(
                            studentId, position.roadmapVersion()).stream()
                    .filter(module -> module.getWeekNumber().equals(position.week()))
                    .toList();
            if (weekModules.isEmpty()) return Optional.empty();
            long completed = weekModules.stream()
                    .filter(module -> module.getStatus() == RoadmapModuleStatus.COMPLETED)
                    .count();
            return Optional.of(upcoming(
                    MilestoneType.ROADMAP_WEEK, key, completed, weekModules.size()));
        });
    }

    private Optional<Integer> firstMissing(
            MilestoneType type,
            List<Integer> thresholds,
            Set<String> achieved) {
        return thresholds.stream()
                .filter(threshold -> !achieved.contains(identity(type, Integer.toString(threshold))))
                .findFirst();
    }

    private UpcomingMilestoneResponse upcoming(
            MilestoneType type,
            String key,
            Number current,
            Number target) {
        return upcoming(type, key, decimal(current), decimal(target));
    }

    private UpcomingMilestoneResponse upcoming(
            MilestoneType type,
            String key,
            BigDecimal current,
            BigDecimal target) {
        BigDecimal safeCurrent = current.max(BigDecimal.ZERO);
        BigDecimal percent = target.signum() == 0
                ? BigDecimal.ZERO
                : safeCurrent.multiply(BigDecimal.valueOf(100))
                        .divide(target, 2, RoundingMode.HALF_UP)
                        .min(BigDecimal.valueOf(100));
        return new UpcomingMilestoneResponse(type.name(), key, safeCurrent, target, percent);
    }

    private BigDecimal decimal(Number value) {
        if (value instanceof BigDecimal decimal) return decimal;
        return BigDecimal.valueOf(value.doubleValue());
    }

    private int activeStreak(StudentStat stat) {
        if (stat == null || stat.getLastActivityDate() == null || stat.getCurrentStreak() == null) return 0;
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        return stat.getLastActivityDate().isBefore(today.minusDays(1)) ? 0 : stat.getCurrentStreak();
    }

    private Set<String> identities(List<LearnerMilestone> milestones) {
        Set<String> result = new HashSet<>();
        milestones.forEach(milestone -> result.add(identity(
                milestone.getMilestoneType(), milestone.getMilestoneKey())));
        return result;
    }

    private String identity(MilestoneType type, String key) {
        return type.name() + ":" + key;
    }

    private AchievedMilestoneResponse toResponse(LearnerMilestone milestone) {
        try {
            Map<String, Object> payload = objectMapper.readValue(milestone.getPayload(), PAYLOAD_TYPE);
            return new AchievedMilestoneResponse(
                    milestone.getMilestoneType().name(),
                    milestone.getMilestoneKey(),
                    milestone.getAchievedAt(),
                    payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Invalid stored milestone payload: " + milestone.getId(), exception);
        }
    }

    /** UI tie-break for equally close upcoming milestones; unrelated to notification priority in MilestoneCatalog. */
    private int upcomingTieBreakPriority(UpcomingMilestoneResponse value) {
        return switch (MilestoneType.valueOf(value.type())) {
            case STREAK -> 4;
            case ACTIVITY_COUNT -> 3;
            case SKILL_MASTERY -> 2;
            case ROADMAP_WEEK -> 1;
            default -> 0;
        };
    }
}
