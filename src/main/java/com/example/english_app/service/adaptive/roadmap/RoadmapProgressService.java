package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.dto.response.roadmap.RoadmapStageDay;
import com.example.english_app.dto.response.roadmap.RoadmapUnlockCondition;
import com.example.english_app.entity.adaptive.RoadmapModuleProgress;
import com.example.english_app.entity.enums.RoadmapItemStatus;
import com.example.english_app.entity.enums.RoadmapModuleStatus;
import com.example.english_app.entity.enums.RoadmapUnlockReason;
import com.example.english_app.entity.onboarding.StudentOnboarding;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.RoadmapModuleProgressRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class RoadmapProgressService {

    private final OnboardingRepository onboardingRepository;
    private final RoadmapContentResolver contentResolver;
    private final RoadmapModuleProgressRepository progressRepository;
    private final RoadmapProgressBatchWriter progressBatchWriter;
    private final RoadmapContentCompletion contentCompletion;

    @Transactional(readOnly = true)
    public RoadmapProgressResult compute(Long studentId) {
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(studentId)
                .orElseThrow(() -> ErrorCode.ROADMAP_NOT_GENERATED.toException());
        return compute(onboarding);
    }

    @Transactional(readOnly = true)
    public RoadmapProgressResult compute(StudentOnboarding onboarding) {
        return calculate(onboarding, false);
    }

    @Transactional
    public RoadmapProgressResult persist(Long studentId) {
        StudentOnboarding onboarding = onboardingRepository.findByStudentId(studentId)
                .orElseThrow(() -> ErrorCode.ROADMAP_NOT_GENERATED.toException());
        return persist(onboarding);
    }

    @Transactional
    public RoadmapProgressResult persist(StudentOnboarding onboarding) {
        return calculate(onboarding, true);
    }

    @Transactional
    public RoadmapProgressResult recalculateAll(Long studentId) {
        return persist(studentId);
    }

    @Transactional
    public RoadmapProgressResult recalculateAll(StudentOnboarding onboarding) {
        return persist(onboarding);
    }

    private RoadmapProgressResult calculate(StudentOnboarding onboarding, boolean shouldPersist) {
        if (onboarding.getRoadmapJson() == null) {
            throw ErrorCode.ROADMAP_NOT_GENERATED.toException();
        }

        RoadmapResponse roadmap = contentResolver.resolve(onboarding);
        Long studentId = onboarding.getStudent().getId();
        int roadmapVersion = onboarding.getRoadmapGenerationVersion() == null
                ? 0
                : onboarding.getRoadmapGenerationVersion();
        LocalDateTime now = LocalDateTime.now();
        List<RoadmapMilestone> milestones = milestones(roadmap);
        if (milestones.isEmpty()) {
            throw new IllegalStateException("Roadmap has no milestones");
        }
        CompletionIndex completionIndex = loadCompletionIndex(studentId, roadmapVersion, milestones);

        List<RoadmapProgressBatchWriter.ProgressUpdate> updates = new ArrayList<>();
        Map<String, RoadmapModuleProgress> byModuleKey = new HashMap<>();

        if (shouldPersist) {
            for (RoadmapMilestone milestone : milestones) {
                List<RoadmapModule> modules = modules(milestone);
                if (modules.isEmpty()) {
                    throw new IllegalStateException("Roadmap contains an empty milestone");
                }
                for (int moduleIndex = 0; moduleIndex < modules.size(); moduleIndex++) {
                    RoadmapModule module = modules.get(moduleIndex);
                    List<Long> contentIds = requireValidModule(module);
                    int totalCount = contentIds.size();
                    int doneCount = completionIndex.doneCount(module.getType(), contentIds);
                    RoadmapModuleStatus status = persistedStatus(doneCount, totalCount);
                    updates.add(new RoadmapProgressBatchWriter.ProgressUpdate(
                            studentId,
                            roadmapVersion,
                            milestone.getWeekNumber(),
                            moduleIndex,
                            module.getModuleKey(),
                            module.getType(),
                            module.getTopicId(),
                            doneCount,
                            totalCount,
                            status,
                            status == RoadmapModuleStatus.COMPLETED ? now : null,
                            now));
                }
            }
            progressBatchWriter.upsertAll(updates);

            List<RoadmapModuleProgress> persisted = progressRepository
                    .findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(
                            studentId, roadmapVersion);
            for (RoadmapModuleProgress progress : persisted) {
                byModuleKey.put(progress.getModuleKey(), progress);
            }
        } else {
            List<RoadmapModuleProgress> persisted = progressRepository
                    .findByStudentIdAndRoadmapVersionOrderByWeekNumberAscModuleIndexAsc(
                            studentId, roadmapVersion);
            for (RoadmapModuleProgress progress : persisted) {
                byModuleKey.put(progress.getModuleKey(), progress);
            }
            for (RoadmapMilestone milestone : milestones) {
                List<RoadmapModule> modules = modules(milestone);
                if (modules.isEmpty()) {
                    throw new IllegalStateException("Roadmap contains an empty milestone");
                }
                for (int moduleIndex = 0; moduleIndex < modules.size(); moduleIndex++) {
                    RoadmapModule module = modules.get(moduleIndex);
                    List<Long> contentIds = requireValidModule(module);
                    int totalCount = contentIds.size();
                    int doneCount = completionIndex.doneCount(module.getType(), contentIds);
                    RoadmapModuleProgress existing = byModuleKey.get(module.getModuleKey());
                    int effectiveDone = existing == null
                            ? doneCount
                            : Math.min(totalCount, Math.max(existing.getDoneCount(), doneCount));
                    RoadmapModuleStatus status = (existing != null && existing.getStatus() == RoadmapModuleStatus.COMPLETED)
                            ? RoadmapModuleStatus.COMPLETED
                            : persistedStatus(effectiveDone, totalCount);
                    LocalDateTime completedAt = (existing != null && existing.getCompletedAt() != null)
                            ? existing.getCompletedAt()
                            : (status == RoadmapModuleStatus.COMPLETED ? now : null);

                    if (existing == null) {
                        byModuleKey.put(module.getModuleKey(), RoadmapModuleProgress.builder()
                                .studentId(studentId)
                                .roadmapVersion(roadmapVersion)
                                .weekNumber(milestone.getWeekNumber())
                                .moduleIndex(moduleIndex)
                                .moduleKey(module.getModuleKey())
                                .moduleType(module.getType())
                                .topicId(module.getTopicId())
                                .doneCount(effectiveDone)
                                .totalCount(totalCount)
                                .status(status)
                                .completedAt(completedAt)
                                .updatedAt(now)
                                .build());
                    } else {
                        existing.setDoneCount(effectiveDone);
                        existing.setStatus(status);
                        if (existing.getCompletedAt() == null && status == RoadmapModuleStatus.COMPLETED) {
                            existing.setCompletedAt(completedAt);
                        }
                    }
                }
            }
        }
        return summarize(roadmap, roadmapVersion, byModuleKey, completionIndex);
    }

    private CompletionIndex loadCompletionIndex(Long studentId, int roadmapVersion, List<RoadmapMilestone> milestones) {
        Set<Long> vocabularyIds = new LinkedHashSet<>();
        Set<Long> speakingIds = new LinkedHashSet<>();
        Set<Long> pronunciationIds = new LinkedHashSet<>();
        Set<Long> skillExerciseIds = new LinkedHashSet<>();

        for (RoadmapMilestone milestone : milestones) {
            for (RoadmapModule module : modules(milestone)) {
                List<Long> ids = requireValidModule(module);
                switch (module.getType()) {
                    case RoadmapContentSnapshotService.VOCABULARY -> vocabularyIds.addAll(ids);
                    case RoadmapContentSnapshotService.SPEAKING -> speakingIds.addAll(ids);
                    case RoadmapContentSnapshotService.IPA_PRONUNCIATION -> pronunciationIds.addAll(ids);
                    case RoadmapContentSnapshotService.READING,
                         RoadmapContentSnapshotService.LISTENING,
                         RoadmapContentSnapshotService.GRAMMAR -> skillExerciseIds.addAll(ids);
                    default -> throw new IllegalStateException(
                            "Unsupported roadmap module type: " + module.getType());
                }
            }
        }

        LocalDateTime startedAt = contentCompletion.roadmapStartedAt(studentId, roadmapVersion);
        return new CompletionIndex(
                contentCompletion.doneIds(studentId, RoadmapContentSnapshotService.VOCABULARY, vocabularyIds,
                        startedAt),
                contentCompletion.doneIds(studentId, RoadmapContentSnapshotService.SPEAKING, speakingIds, startedAt),
                contentCompletion.doneIds(studentId, RoadmapContentSnapshotService.IPA_PRONUNCIATION,
                        pronunciationIds, startedAt),
                contentCompletion.doneIds(studentId, RoadmapContentSnapshotService.READING, skillExerciseIds,
                        startedAt));
    }

    private RoadmapProgressResult summarize(
            RoadmapResponse roadmap,
            int roadmapVersion,
            Map<String, RoadmapModuleProgress> progressByModuleKey,
            CompletionIndex completionIndex) {
        List<RoadmapMilestone> milestones = milestones(roadmap);
        int totalModules = 0;
        int completedModules = 0;
        int completedWeeks = 0;
        int totalItems = 0;
        int completedItems = 0;
        boolean allPriorWeeksCompleted = true;
        Integer currentWeek = null;
        RoadmapModule firstInProgress = null;
        RoadmapModule firstAvailable = null;
        RoadmapModule firstOfCurrentDay = null;
        Integer currentDay = null;

        for (RoadmapMilestone milestone : milestones) {
            List<RoadmapModule> weekModules = modules(milestone);
            if (weekModules.isEmpty()) {
                throw new IllegalStateException("Roadmap contains an empty milestone");
            }

            boolean weekCompleted = true;
            int weekTotalItems = 0;
            int weekCompletedItems = 0;
            for (RoadmapModule module : weekModules) {
                RoadmapModuleProgress progress = requireProgress(module, progressByModuleKey);
                totalModules++;
                totalItems += progress.getTotalCount();
                completedItems += progress.getDoneCount();
                weekTotalItems += progress.getTotalCount();
                weekCompletedItems += progress.getDoneCount();
                if (progress.getStatus() == RoadmapModuleStatus.COMPLETED) {
                    completedModules++;
                } else {
                    weekCompleted = false;
                }
            }

            boolean weekAccessible = allPriorWeeksCompleted || weekCompleted;
            RoadmapUnlockCondition unlockCondition = weekAccessible
                    ? null
                    : previousWeekCondition(milestone.getWeekNumber());

            for (RoadmapModule module : weekModules) {
                RoadmapModuleProgress progress = requireProgress(module, progressByModuleKey);
                enrich(module, progress, weekAccessible, unlockCondition);
                if (weekAccessible && progress.getStatus() != RoadmapModuleStatus.COMPLETED) {
                    if (currentWeek == null) currentWeek = milestone.getWeekNumber();
                    if (firstAvailable == null) firstAvailable = module;
                    if (firstInProgress == null
                            && progress.getStatus() == RoadmapModuleStatus.IN_PROGRESS) {
                        firstInProgress = module;
                    }
                }
            }

            List<RoadmapStageDay> stageDays = enrichDays(weekModules, progressByModuleKey, completionIndex);
            Integer stageDay = weekAccessible && !weekCompleted ? firstOpenDay(stageDays) : null;
            milestone.setDays(stageDays.isEmpty() ? null : stageDays);
            milestone.setCurrentDay(stageDay);
            if (stageDay != null && Objects.equals(currentWeek, milestone.getWeekNumber()) && currentDay == null) {
                currentDay = stageDay;
                firstOfCurrentDay = firstModuleOpenOn(weekModules, stageDay);
            }

            if (weekCompleted) completedWeeks++;
            double weekPercent = percent(weekCompletedItems, weekTotalItems);
            milestone.setStatus(apiStatus(weekCompleted, weekAccessible, weekCompletedItems > 0));
            milestone.setCompleted(weekCompleted);
            milestone.setAccessible(weekAccessible);
            milestone.setProgressPercent(roundOneDecimal(weekPercent));
            milestone.setUnlockCondition(unlockCondition);
            allPriorWeeksCompleted = allPriorWeeksCompleted && weekCompleted;
        }

        boolean roadmapCompleted = totalModules > 0 && completedModules == totalModules;
        RoadmapModule currentModule = firstOfCurrentDay != null ? firstOfCurrentDay
                : firstInProgress != null ? firstInProgress : firstAvailable;
        if (roadmapCompleted) {
            currentWeek = null;
            currentDay = null;
            currentModule = null;
        }
        double overallProgress = percent(completedItems, totalItems);
        String currentCefr = roadmap.getCurrentCefrLevel() != null
                ? roadmap.getCurrentCefrLevel()
                : roadmap.getCefrLevel();

        RoadmapProgressResponse response = RoadmapProgressResponse.builder()
                .roadmapVersion(roadmapVersion)
                .schemaVersion(roadmap.getSchemaVersion())
                .status(apiStatus(roadmapCompleted, true, completedItems > 0))
                .completed(roadmapCompleted)
                .currentCefrLevel(currentCefr)
                .targetCefrLevel(roadmap.getTargetCefrLevel())
                .cefrLevel(roadmap.getCefrLevel())
                .totalWeeks(milestones.size())
                .completedWeeks(completedWeeks)
                .currentWeek(currentWeek)
                .currentDay(currentDay)
                .totalModules(totalModules)
                .completedModules(completedModules)
                .percentCompleted(roundOneDecimal(overallProgress))
                .currentModuleKey(currentModule == null ? null : currentModule.getModuleKey())
                .nextSuggestedModule(currentModule == null ? null : currentModule.getTitle())
                .milestones(milestones)
                .build();
        return new RoadmapProgressResult(roadmap, response);
    }

    /** Fills each module day's progress and sums the stage's days; a completed module counts all its days done. */
    private List<RoadmapStageDay> enrichDays(
            List<RoadmapModule> modules,
            Map<String, RoadmapModuleProgress> progressByModuleKey,
            CompletionIndex completionIndex) {
        Map<Integer, int[]> totals = new TreeMap<>();
        for (RoadmapModule module : modules) {
            if (module.getDays() == null) continue;
            boolean moduleCompleted = requireProgress(module, progressByModuleKey).getStatus()
                    == RoadmapModuleStatus.COMPLETED;
            for (RoadmapModuleDay day : module.getDays()) {
                int total = day.getContentItemIds().size();
                List<Long> remaining = moduleCompleted
                        ? List.of()
                        : completionIndex.remaining(module.getType(), day.getContentItemIds());
                int done = total - remaining.size();
                day.setDoneCount(done);
                day.setCompleted(remaining.isEmpty());
                day.setRemainingContentItemIds(remaining);
                int[] sum = totals.computeIfAbsent(day.getDayNumber(), ignored -> new int[2]);
                sum[0] += total;
                sum[1] += done;
            }
        }
        return totals.entrySet().stream()
                .map(entry -> RoadmapStageDay.builder()
                        .dayNumber(entry.getKey())
                        .totalCount(entry.getValue()[0])
                        .doneCount(entry.getValue()[1])
                        .completed(entry.getValue()[1] >= entry.getValue()[0])
                        .build())
                .toList();
    }

    private Integer firstOpenDay(List<RoadmapStageDay> days) {
        return days.stream().filter(day -> !day.isCompleted())
                .map(RoadmapStageDay::getDayNumber).findFirst().orElse(null);
    }

    private RoadmapModule firstModuleOpenOn(List<RoadmapModule> modules, int dayNumber) {
        return modules.stream()
                .filter(module -> module.getDays() != null && module.getDays().stream()
                        .anyMatch(day -> day.getDayNumber() == dayNumber && !Boolean.TRUE.equals(day.getCompleted())))
                .findFirst()
                .orElse(null);
    }

    private void enrich(
            RoadmapModule module,
            RoadmapModuleProgress progress,
            boolean accessible,
            RoadmapUnlockCondition unlockCondition) {
        boolean completed = progress.getStatus() == RoadmapModuleStatus.COMPLETED;
        boolean effectiveAccessible = accessible || completed;
        module.setStatus(apiStatus(completed, effectiveAccessible, progress.getDoneCount() > 0));
        module.setCompleted(completed);
        module.setAccessible(effectiveAccessible);
        module.setDoneCount(progress.getDoneCount());
        module.setTotalCount(progress.getTotalCount());
        module.setProgressPercent(roundOneDecimal(percent(
                progress.getDoneCount(), progress.getTotalCount())));
        module.setUnlockCondition(!effectiveAccessible ? unlockCondition : null);
        module.setCompletedAt(progress.getCompletedAt());
    }

    private RoadmapModuleProgress requireProgress(
            RoadmapModule module,
            Map<String, RoadmapModuleProgress> progressByModuleKey) {
        RoadmapModuleProgress progress = progressByModuleKey.get(module.getModuleKey());
        if (progress == null) {
            throw new IllegalStateException("Missing progress for module " + module.getModuleKey());
        }
        int snapshotSize = requireValidModule(module).size();
        if (progress.getTotalCount() != snapshotSize) {
            throw new IllegalStateException("Roadmap snapshot changed for module " + module.getModuleKey());
        }
        return progress;
    }

    private List<Long> requireValidModule(RoadmapModule module) {
        if (module == null || module.getModuleKey() == null || module.getModuleKey().isBlank()) {
            throw new IllegalStateException("Roadmap contains a module without moduleKey");
        }
        if (module.getModuleKey().length() > 120) {
            throw new IllegalStateException("Roadmap moduleKey exceeds 120 characters");
        }
        List<Long> contentIds = module.getContentItemIds();
        if (contentIds == null || contentIds.isEmpty()) {
            throw new IllegalStateException("Roadmap module has no content: " + module.getModuleKey());
        }
        if (contentIds.stream().anyMatch(java.util.Objects::isNull)
                || contentIds.stream().distinct().count() != contentIds.size()
                || module.getItemCount() != contentIds.size()) {
            throw new IllegalStateException(
                    "Roadmap module has an invalid content snapshot: " + module.getModuleKey());
        }
        return contentIds;
    }

    private RoadmapModuleStatus persistedStatus(int doneCount, int totalCount) {
        if (totalCount <= 0) {
            throw new IllegalStateException("Roadmap module totalCount must be positive");
        }
        if (doneCount >= totalCount) return RoadmapModuleStatus.COMPLETED;
        if (doneCount > 0) return RoadmapModuleStatus.IN_PROGRESS;
        return RoadmapModuleStatus.NOT_STARTED;
    }

    private RoadmapItemStatus apiStatus(boolean completed, boolean accessible, boolean started) {
        if (completed) return RoadmapItemStatus.COMPLETED;
        if (!accessible) return RoadmapItemStatus.LOCKED;
        if (started) return RoadmapItemStatus.IN_PROGRESS;
        return RoadmapItemStatus.AVAILABLE;
    }

    private RoadmapUnlockCondition previousWeekCondition(int weekNumber) {
        return RoadmapUnlockCondition.builder()
                .reasonCode(RoadmapUnlockReason.PREVIOUS_WEEK_REQUIRED)
                .prerequisiteWeek(Math.max(1, weekNumber - 1))
                .build();
    }

    private double percent(int doneCount, int totalCount) {
        if (totalCount <= 0) return 0.0;
        return doneCount * 100.0 / totalCount;
    }

    private double roundOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private List<RoadmapMilestone> milestones(RoadmapResponse roadmap) {
        return roadmap.getMilestones() == null ? Collections.emptyList() : roadmap.getMilestones();
    }

    private List<RoadmapModule> modules(RoadmapMilestone milestone) {
        return milestone.getModules() == null ? Collections.emptyList() : milestone.getModules();
    }

    private record CompletionIndex(
            Set<Long> vocabularyIds,
            Set<Long> speakingIds,
            Set<Long> pronunciationIds,
            Set<Long> skillExerciseIds) {

        int doneCount(String moduleType, List<Long> contentIds) {
            Set<Long> completedIds = completed(moduleType);
            return Math.toIntExact(contentIds.stream()
                    .filter(completedIds::contains)
                    .distinct()
                    .count());
        }

        List<Long> remaining(String moduleType, List<Long> contentIds) {
            Set<Long> completedIds = completed(moduleType);
            return contentIds.stream().filter(id -> !completedIds.contains(id)).toList();
        }

        private Set<Long> completed(String moduleType) {
            return switch (moduleType) {
                case RoadmapContentSnapshotService.VOCABULARY -> vocabularyIds;
                case RoadmapContentSnapshotService.SPEAKING -> speakingIds;
                case RoadmapContentSnapshotService.IPA_PRONUNCIATION -> pronunciationIds;
                case RoadmapContentSnapshotService.READING,
                     RoadmapContentSnapshotService.LISTENING,
                     RoadmapContentSnapshotService.GRAMMAR -> skillExerciseIds;
                default -> throw new IllegalStateException(
                        "Unsupported roadmap module type: " + moduleType);
            };
        }
    }

    public record RoadmapProgressResult(
            RoadmapResponse roadmap,
            RoadmapProgressResponse progress) {
    }
}
