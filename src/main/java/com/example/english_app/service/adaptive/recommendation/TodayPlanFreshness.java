package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.adaptive.TodayPlan;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.classroom.AssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Decides whether today's stored plan can be served without rebuilding it. Learning activities mark the plan dirty
 * through learning events; changes without an event (a teacher publishing an assignment) are caught by comparing
 * assignment timestamps, and anything else (syllabus edits) by the refresh interval.
 */
@Component
@RequiredArgsConstructor
public class TodayPlanFreshness {

    private final LearnerProfileRepository profileRepository;
    private final AssignmentRepository assignmentRepository;
    private final RoadmapModuleProgressRepository roadmapProgressRepository;
    private final AdaptiveRecommendationProperties properties;

    public boolean isFresh(TodayPlan plan, int budget, LocalDateTime now) {
        if (plan == null || Boolean.TRUE.equals(plan.getDirty())
                || !properties.getRulesVersion().equals(plan.getRulesVersion())
                || !Objects.equals(plan.getBudgetMinutes(), budget)
                || plan.getExpiresAt() == null || !plan.getExpiresAt().isAfter(now)
                || plan.getGeneratedAt() == null
                || plan.getGeneratedAt().isBefore(now.minusMinutes(properties.getRefreshAfterMinutes()))) {
            return false;
        }
        Long profileVersion = profileRepository.findById(plan.getStudentId())
                .map(LearnerProfile::getProfileVersion)
                .orElse(null);
        if (!Objects.equals(profileVersion, plan.getProfileVersion())) {
            return false;
        }
        LocalDateTime assignmentChange = assignmentRepository.findLatestChangeForStudent(plan.getStudentId());
        return assignmentChange == null || !assignmentChange.isAfter(plan.getGeneratedAt());
    }

    /** Stored done counts of the current roadmap (moduleKey → done), read without recalculating the roadmap. */
    public Map<String, Integer> storedRoadmapProgress(StudentOnboarding onboarding) {
        Integer version = onboarding.getRoadmapGenerationVersion();
        if (version == null) {
            return Map.of();
        }
        return roadmapProgressRepository
                .findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(
                        onboarding.getStudent().getId(), version)
                .stream()
                .collect(Collectors.toMap(
                        RoadmapModuleProgress::getModuleKey,
                        progress -> progress.getDoneCount() == null ? 0 : progress.getDoneCount(),
                        (first, second) -> first));
    }
}
