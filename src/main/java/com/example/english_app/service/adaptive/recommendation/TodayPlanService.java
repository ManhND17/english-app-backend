package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.config.AdaptiveRecommendationProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.adaptive.TodayPlanItemResponse;
import com.example.english_app.dto.response.adaptive.TodayPlanResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.adaptive.TodayPlan;
import com.example.english_app.entity.adaptive.TodayPlanItem;
import com.example.english_app.entity.enums.LearnerSkill;
import com.example.english_app.entity.enums.RecommendationReasonCode;
import com.example.english_app.entity.enums.TodayPlanItemStatus;
import com.example.english_app.entity.enums.TodayPlanItemType;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerSkillStateRepository;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.example.english_app.repository.adaptive.TodayPlanItemRepository;
import com.example.english_app.repository.adaptive.TodayPlanRepository;
import com.example.english_app.repository.gamification.StudentStatRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.adaptive.learner.LearnerProfileService;
import com.example.english_app.service.adaptive.roadmap.RoadmapProgressService;
import com.example.english_app.service.onboarding.GoalSurveyParser;
import com.example.english_app.util.StreakCalculator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import lombok.RequiredArgsConstructor;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TodayPlanService {

    private static final String EMPTY_REASON = "NO_ELIGIBLE_ACTIVITIES";

    private final UserRepository userRepository;
    private final OnboardingRepository onboardingRepository;
    private final LearnerProfileService learnerProfileService;
    private final LearnerSkillStateRepository skillStateRepository;
    private final RoadmapProgressService roadmapProgressService;
    private final List<TodayPlanCandidateSource> candidateSources;
    private final RecommendationScorer scorer;
    private final RecommendationLog recommendationLog;
    private final TodayPlanCompletionService completionService;
    private final TodayPlanRepository planRepository;
    private final TodayPlanItemRepository itemRepository;
    private final StudentStatRepository studentStatRepository;
    private final StudentDailyActivityRepository dailyActivityRepository;
    private final GoalSurveyParser goalSurveyParser;
    private final TodayPlanFreshness freshness;
    private final AdaptiveRecommendationProperties properties;
    private final ObjectMapper objectMapper;
    private final EntityManager entityManager;

    @Retryable(
            retryFor = {
                ObjectOptimisticLockingFailureException.class,
                OptimisticLockException.class
            },
            maxAttempts = 2,
            backoff = @Backoff(delay = 50)
    )
    @Transactional
    public TodayPlanResponse getTodayPlan(Long studentId, Integer requestedBudgetMinutes) {
        LocalDateTime now = LocalDateTime.now(AppTimeZone.ZONE);
        LocalDate today = now.toLocalDate();
        StudentOnboarding onboarding = onboardingRepository.findByStudentIdWithUser(studentId)
                .orElseThrow(() -> ErrorCode.ROADMAP_NOT_GENERATED.toException());
        GoalSurveyParser.ParsedGoalSurvey survey = goalSurveyParser.parse(onboarding.getGoalSurveyJson());
        int budget = resolveBudget(requestedBudgetMinutes, survey.dailyStudyMinutes());

        TodayPlanResponse stored = storedPlanIfUnchanged(studentId, today, now, budget, onboarding);
        if (stored != null) {
            return stored;
        }

        userRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        LearnerProfile profile = learnerProfileService.ensureProfile(studentId);
        RoadmapProgressService.RoadmapProgressResult roadmap = roadmapProgressService
                .compute(onboarding);
        TodayPlanContext context = new TodayPlanContext(
                studentId,
                today,
                now,
                onboarding,
                survey,
                profile,
                skillStateRepository.findByStudentIdOrderBySkillAsc(studentId),
                roadmap.roadmap(),
                roadmap.progress(),
                populationMastery());

        TodayPlan plan = planRepository.findForUpdate(studentId, today, AppTimeZone.ID).orElse(null);
        if (plan != null) {
            entityManager.refresh(plan);
        }
        List<TodayPlanItem> items = plan == null
                ? new ArrayList<>()
                : new ArrayList<>(itemRepository.findByPlanIdOrderByPositionAsc(plan.getId()));
        if (plan != null) {
            completionService.reconcile(studentId, items, roadmap.progress(), now);
            recommendationLog.track(items, context.skillStates(), now);
        }

        Map<String, TodayPlanItem> lockedItems = items.stream()
                .filter(item -> item.getStatus() == TodayPlanItemStatus.IN_PROGRESS
                        || item.getStatus() == TodayPlanItemStatus.COMPLETED)
                .collect(java.util.stream.Collectors.toMap(
                        TodayPlanItem::getRecommendationId,
                        item -> item,
                        (left, right) -> left));
        int lockedMinutes = lockedItems.values().stream()
                .mapToInt(TodayPlanItem::getEstimatedMinutes).sum();
        // The roadmap lessons are fixed by the first plan of the day: finishing them must not pull more lessons in
        // until tomorrow, and the share cut to the budget stays whole while the learner works through it.
        Set<String> roadmapLessonsOffered = items.stream()
                .filter(item -> item.getType() == TodayPlanItemType.ROADMAP_MODULE)
                .filter(item -> item.getStatus() != TodayPlanItemStatus.REMOVED)
                .filter(item -> item.getTarget().path("roadmapVersion").asInt(-1)
                        == roadmap.progress().getRoadmapVersion())
                .map(item -> roadmapLesson(item.getTarget()))
                .collect(java.util.stream.Collectors.toSet());
        List<TodayPlanCandidate> candidates = candidateSources.stream()
                .flatMap(source -> source.collect(context).stream())
                .filter(candidate -> !lockedItems.containsKey(recommendationId(today, candidate)))
                .filter(candidate -> candidate.type() != TodayPlanItemType.ROADMAP_MODULE
                        || roadmapLessonsOffered.isEmpty()
                        || roadmapLessonsOffered.contains(roadmapLesson(candidate.target())))
                .toList();
        List<TodayPlanCandidate> selected = applyKeepStreak(studentId, today, scorer.select(
                candidates, Math.max(0, budget - lockedMinutes), !roadmapLessonsOffered.isEmpty()));
        String inputHash = inputHash(profile.getProfileVersion(), budget, selected);

        boolean newlyCreated = plan == null;
        boolean regenerate = newlyCreated
                || Boolean.TRUE.equals(plan.getDirty())
                || !inputHash.equals(plan.getInputHash())
                || !properties.getRulesVersion().equals(plan.getRulesVersion())
                || !Objects.equals(plan.getProfileVersion(), profile.getProfileVersion())
                || plan.getBudgetMinutes() != budget;
        if (plan == null) {
            plan = createPlan(studentId, today, now, profile.getProfileVersion(), budget, inputHash);
            plan = planRepository.saveAndFlush(plan);
        }
        List<RecommendationLog.Shown> shown = List.of();
        if (regenerate) {
            shown = replan(plan, items, selected, now, newlyCreated);
            plan.setProfileVersion(profile.getProfileVersion());
            plan.setRulesVersion(properties.getRulesVersion());
            plan.setBudgetMinutes(budget);
            plan.setInputHash(inputHash);
            plan.setDirty(false);
            plan.setGeneratedAt(now);
            plan.setExpiresAt(today.plusDays(1).atStartOfDay());
            plan.setUpdatedAt(now);
        }

        List<TodayPlanItem> active = activeItems(items);
        updateSummary(plan, active);
        planRepository.save(plan);
        if (!items.isEmpty()) itemRepository.saveAll(items);
        recommendationLog.shown(studentId, shown, context.skillStates(), now);
        return response(plan, active);
    }

    /**
     * Read-only fast path: serves today's stored plan when nothing that feeds it has changed. Any change, including
     * an item completed since the last build, falls through to the locking rebuild, so this path never writes.
     */
    /**
     * The plan the student was given on {@code date}, exactly as stored: never generated nor refreshed here, so a
     * teacher looking at it does not change the student's plan. Empty when the student did not open it that day.
     */
    @Transactional(readOnly = true)
    public Optional<TodayPlanResponse> storedPlan(Long studentId, LocalDate date) {
        return planRepository.findByStudentIdAndPlanDateAndTimezone(studentId, date, AppTimeZone.ID)
                .map(plan -> response(plan, activeItems(itemRepository.findByPlanIdOrderByPositionAsc(plan.getId()))));
    }

    private Map<LearnerSkill, Double> populationMastery() {
        Map<LearnerSkill, Double> averages = new EnumMap<>(LearnerSkill.class);
        skillStateRepository.averageMasteryBySkill().stream()
                .filter(average -> average.getSkill() != null && average.getMastery() != null)
                .forEach(average -> averages.put(average.getSkill(), average.getMastery()));
        return averages;
    }

    private TodayPlanResponse storedPlanIfUnchanged(
            Long studentId, LocalDate today, LocalDateTime now, int budget, StudentOnboarding onboarding) {
        TodayPlan plan = planRepository.findByStudentIdAndPlanDateAndTimezone(studentId, today, AppTimeZone.ID)
                .orElse(null);
        if (!freshness.isFresh(plan, budget, now)) {
            return null;
        }
        List<TodayPlanItem> items = itemRepository.findByPlanIdOrderByPositionAsc(plan.getId());
        if (completionService.reconcileWithRoadmapDone(
                studentId, items, freshness.storedRoadmapProgress(onboarding), now)) {
            return null;
        }
        return response(plan, activeItems(items));
    }

    private List<TodayPlanItem> activeItems(List<TodayPlanItem> items) {
        return items.stream()
                .filter(item -> item.getStatus() != TodayPlanItemStatus.REMOVED)
                .sorted(Comparator.comparingInt(TodayPlanItem::getPosition))
                .toList();
    }

    private TodayPlan createPlan(
            Long studentId,
            LocalDate date,
            LocalDateTime now,
            long profileVersion,
            int budget,
            String inputHash) {
        return TodayPlan.builder()
                .studentId(studentId)
                .planDate(date)
                .timezone(AppTimeZone.ID)
                .revision(1)
                .profileVersion(profileVersion)
                .rulesVersion(properties.getRulesVersion())
                .budgetMinutes(budget)
                .inputHash(inputHash)
                .generatedAt(now)
                .expiresAt(date.plusDays(1).atStartOfDay())
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    /** Updates the items to the new selection; returns the items shown for the first time (or again after removal). */
    private List<RecommendationLog.Shown> replan(
            TodayPlan plan,
            List<TodayPlanItem> items,
            List<TodayPlanCandidate> selected,
            LocalDateTime now,
            boolean newlyCreated) {
        int revision = newlyCreated ? 1 : plan.getRevision() + 1;
        plan.setRevision(revision);
        Map<String, TodayPlanItem> byRecommendation = new HashMap<>();
        items.forEach(item -> byRecommendation.put(item.getRecommendationId(), item));
        Map<String, TodayPlanCandidate> selectedById = new LinkedHashMap<>();
        selected.forEach(candidate -> selectedById.put(recommendationId(plan.getPlanDate(), candidate), candidate));

        List<RecommendationLog.Shown> shown = new ArrayList<>();
        int position = 0;
        for (Map.Entry<String, TodayPlanCandidate> entry : selectedById.entrySet()) {
            TodayPlanItem item = byRecommendation.get(entry.getKey());
            if (item == null || item.getStatus() == TodayPlanItemStatus.REMOVED) {
                if (item == null) {
                    item = new TodayPlanItem();
                    item.setPlanId(plan.getId());
                    item.setRecommendationId(entry.getKey());
                    item.setCreatedAt(now);
                    item.setStatus(TodayPlanItemStatus.TODO);
                    item.setCompletedUnits(0);
                    items.add(item);
                }
                shown.add(new RecommendationLog.Shown(item, entry.getValue()));
            }
            if (item.getStatus() == TodayPlanItemStatus.TODO
                    || item.getStatus() == TodayPlanItemStatus.REMOVED) {
                copyCandidate(item, entry.getValue());
                item.setStatus(entry.getValue().completedUnits() > 0
                        ? TodayPlanItemStatus.IN_PROGRESS : TodayPlanItemStatus.TODO);
                item.setCompletedUnits(entry.getValue().completedUnits());
                item.setCompletedAt(null);
            }
            item.setPosition(position++);
            item.setLastIncludedRevision(revision);
            item.setUpdatedAt(now);
        }

        for (TodayPlanItem item : items) {
            if (selectedById.containsKey(item.getRecommendationId())) continue;
            if (item.getStatus() == TodayPlanItemStatus.TODO) {
                item.setStatus(TodayPlanItemStatus.REMOVED);
            } else if (item.getStatus() != TodayPlanItemStatus.REMOVED) {
                item.setPosition(position++);
            }
            item.setUpdatedAt(now);
        }
        return shown;
    }

    private void copyCandidate(TodayPlanItem item, TodayPlanCandidate candidate) {
        item.setType(candidate.type());
        item.setTitle(TodayPlanWording.clip(candidate.title(), TodayPlanWording.TITLE_LENGTH));
        item.setDescription(TodayPlanWording.clip(candidate.description(), TodayPlanWording.DESCRIPTION_LENGTH));
        item.setSkill(candidate.skill());
        item.setTarget(candidate.target());
        item.setNavigation(candidate.navigation());
        item.setReasonCode(candidate.reasonCode());
        item.setReasonParams(candidate.reasonParams());
        item.setPriority(candidate.priority());
        item.setEstimatedMinutes(candidate.estimatedMinutes());
        item.setTotalUnits(candidate.totalUnits());
        item.setSourceSnapshot(candidate.sourceSnapshot());
    }

    private void updateSummary(TodayPlan plan, List<TodayPlanItem> active) {
        int estimated = active.stream().mapToInt(TodayPlanItem::getEstimatedMinutes).sum();
        int completed = active.stream().mapToInt(item -> (int) Math.round(
                item.getEstimatedMinutes() * item.getCompletedUnits().doubleValue()
                        / item.getTotalUnits())).sum();
        plan.setEstimatedMinutes(estimated);
        plan.setCompletedMinutes(Math.min(completed, estimated));
        plan.setProgressPercent(estimated == 0
                ? BigDecimal.ZERO.setScale(2)
                : BigDecimal.valueOf(completed * 100.0 / estimated)
                        .setScale(2, RoundingMode.HALF_UP));
    }

    private TodayPlanResponse response(TodayPlan plan, List<TodayPlanItem> items) {
        List<TodayPlanItemResponse> activities = items.stream().map(this::response).toList();
        String next = items.stream()
                .filter(item -> item.getStatus() != TodayPlanItemStatus.COMPLETED)
                .map(TodayPlanItem::getRecommendationId)
                .findFirst().orElse(null);
        boolean completed = !items.isEmpty() && next == null;
        return TodayPlanResponse.builder()
                .date(plan.getPlanDate())
                .timezone(plan.getTimezone())
                .revision(plan.getRevision())
                .generatedAt(plan.getGeneratedAt())
                .expiresAt(plan.getExpiresAt())
                .profileVersion(plan.getProfileVersion())
                .rulesVersion(plan.getRulesVersion())
                .budgetMinutes(plan.getBudgetMinutes())
                .estimatedMinutes(plan.getEstimatedMinutes())
                .completedMinutes(plan.getCompletedMinutes())
                .progressPercent(plan.getProgressPercent())
                .completed(completed)
                .nextRecommendationId(next)
                .emptyReason(items.isEmpty() ? EMPTY_REASON : null)
                .activities(activities)
                .build();
    }

    private TodayPlanItemResponse response(TodayPlanItem item) {
        BigDecimal progress = BigDecimal.valueOf(item.getCompletedUnits() * 100.0 / item.getTotalUnits())
                .setScale(2, RoundingMode.HALF_UP);
        return TodayPlanItemResponse.builder()
                .recommendationId(item.getRecommendationId())
                .type(item.getType())
                .title(item.getTitle())
                .description(item.getDescription())
                .skill(item.getSkill())
                .estimatedMinutes(item.getEstimatedMinutes())
                .target(item.getTarget())
                .navigation(item.getNavigation())
                .reasonCode(item.getReasonCode())
                .reasonParams(item.getReasonParams())
                .priority(item.getPriority())
                .status(item.getStatus())
                .completedUnits(item.getCompletedUnits())
                .totalUnits(item.getTotalUnits())
                .progressPercent(progress)
                .completed(item.getStatus() == TodayPlanItemStatus.COMPLETED)
                .completedAt(item.getCompletedAt())
                .build();
    }

    private int resolveBudget(Integer requested, Integer surveyBudget) {
        int budget = requested != null
                ? requested
                : surveyBudget != null ? surveyBudget : properties.getDefaultBudgetMinutes();
        if (budget < 5 || budget > 120) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "budgetMinutes must be between 5 and 120");
        }
        return budget;
    }

    private List<TodayPlanCandidate> applyKeepStreak(
            Long studentId,
            LocalDate today,
            List<TodayPlanCandidate> selected) {
        short streak = studentStatRepository.findByStudentId(studentId)
                .map(stat -> StreakCalculator.activeStreakShort(stat, today))
                .orElse((short) 0);
        boolean studiedToday = dailyActivityRepository.findByStudentIdAndActivityDate(studentId, today)
                .map(activity -> activity.getActivityCount() > 0)
                .orElse(false)
                || completionService.hasLearningActivitySince(studentId, today.atStartOfDay());
        if (streak < 3 || studiedToday || selected.isEmpty()) return selected;

        // Roadmap items keep their week/day reason, which the app shows.
        TodayPlanCandidate shortest = selected.stream()
                .filter(candidate -> candidate.priority() == null)
                .filter(candidate -> candidate.type() != TodayPlanItemType.ROADMAP_MODULE)
                .min(Comparator.comparingInt(TodayPlanCandidate::estimatedMinutes))
                .orElse(null);
        if (shortest == null) return selected;
        var reason = objectMapper.createObjectNode().put("streak", streak);
        TodayPlanCandidate replacement = shortest.withReason(RecommendationReasonCode.KEEP_STREAK, reason);
        return selected.stream().map(candidate -> candidate == shortest ? replacement : candidate).toList();
    }

    private String inputHash(long profileVersion, int budget, List<TodayPlanCandidate> selected) {
        StringBuilder input = new StringBuilder()
                .append(profileVersion).append('|')
                .append(properties.getRulesVersion()).append('|')
                .append(budget);
        selected.forEach(candidate -> input.append('|').append(candidate.type())
                .append(':').append(json(candidate.target()))
                .append(':').append(candidate.reasonCode())
                .append(':').append(json(candidate.reasonParams()))
                .append(':').append(json(candidate.sourceSnapshot()))
                .append(':').append(candidate.estimatedMinutes())
                .append(':').append(candidate.completedUnits())
                .append(':').append(candidate.totalUnits()));
        return sha256(input.toString());
    }

    /** Stage, day and module of a roadmap item; items made before roadmap days existed match no lesson. */
    private static String roadmapLesson(com.fasterxml.jackson.databind.JsonNode target) {
        return target.path("week").asText() + ":" + target.path("day").asText() + ":"
                + target.path("moduleKey").asText();
    }

    private String recommendationId(LocalDate date, TodayPlanCandidate candidate) {
        return sha256(date + "|" + candidate.type() + "|" + json(candidate.target()));
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Cannot serialize Today Plan input", exception);
        }
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
