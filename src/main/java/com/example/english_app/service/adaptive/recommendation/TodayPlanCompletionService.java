package com.example.english_app.service.adaptive.recommendation;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.entity.adaptive.TodayPlanItem;
import com.example.english_app.entity.enums.ExerciseAttemptStatus;
import com.example.english_app.entity.enums.RoadmapCheckpointStatus;
import com.example.english_app.entity.enums.TodayPlanItemStatus;
import com.example.english_app.repository.adaptive.RoadmapStageCheckpointRepository;
import com.example.english_app.repository.course.AssignmentSubmissionRepository;
import com.example.english_app.repository.ipa.PronunciationPracticeLogRepository;
import com.example.english_app.repository.practice.SkillExerciseAttemptRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentCompletion;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class TodayPlanCompletionService {

    private final StudentVocabularyProgressRepository vocabularyProgressRepository;
    private final PronunciationPracticeLogRepository pronunciationPracticeRepository;
    private final SpeakingSessionRepository speakingSessionRepository;
    private final AssignmentSubmissionRepository assignmentSubmissionRepository;
    private final SkillExerciseAttemptRepository skillExerciseAttemptRepository;
    private final RoadmapContentCompletion roadmapContentCompletion;
    private final RoadmapStageCheckpointRepository checkpointRepository;

    public boolean reconcile(
            Long studentId,
            List<TodayPlanItem> items,
            RoadmapProgressResponse roadmapProgress,
            LocalDateTime now) {
        return reconcileWithRoadmapDone(studentId, items, roadmapDoneCounts(roadmapProgress), now);
    }

    /** Same as above with the roadmap done counts already known (moduleKey -> done); null keeps stored units. */
    public boolean reconcileWithRoadmapDone(
            Long studentId,
            List<TodayPlanItem> items,
            Map<String, Integer> roadmapDone,
            LocalDateTime now) {
        boolean changed = false;
        for (TodayPlanItem item : items) {
            if (item.getStatus() == TodayPlanItemStatus.REMOVED) continue;
            int completedUnits = completedUnits(studentId, item, roadmapDone);
            completedUnits = Math.max(0, Math.min(completedUnits, item.getTotalUnits()));
            TodayPlanItemStatus status = status(completedUnits, item.getTotalUnits());
            if (item.getCompletedUnits() != completedUnits || item.getStatus() != status) {
                item.setCompletedUnits(completedUnits);
                item.setStatus(status);
                item.setCompletedAt(status == TodayPlanItemStatus.COMPLETED
                        ? firstNonNull(item.getCompletedAt(), now)
                        : null);
                item.setUpdatedAt(now);
                changed = true;
            }
        }
        return changed;
    }

    public boolean hasLearningActivitySince(Long studentId, LocalDateTime since) {
        return vocabularyProgressRepository
                .countByStudentIdAndLastPracticedAtGreaterThanEqual(studentId, since) > 0
                || pronunciationPracticeRepository
                .countByStudentIdAndPracticedAtGreaterThanEqual(studentId, since) > 0
                || speakingSessionRepository
                .countByStudentIdAndEndedAtGreaterThanEqual(studentId, since) > 0
                || skillExerciseAttemptRepository.existsByStudentIdAndStatusAndSubmittedAtGreaterThanEqual(
                        studentId, ExerciseAttemptStatus.SUBMITTED, since);
    }

    private int completedUnits(
            Long studentId,
            TodayPlanItem item,
            Map<String, Integer> roadmapDone) {
        LocalDateTime since = firstNonNull(item.getCreatedAt(), LocalDateTime.of(1970, 1, 1, 0, 0));
        return switch (item.getType()) {
            case VOCABULARY_REVIEW, VOCABULARY_TOPIC -> vocabularyCompletedUnits(
                    studentId, item, since);
            case ROADMAP_MODULE -> roadmapCompletedUnits(studentId, item, roadmapDone);
            case ROADMAP_CHECKPOINT -> checkpointRepository.existsByStudentIdAndRoadmapVersionAndWeekNumberAndStatus(
                    studentId, required(item.getTarget(), "roadmapVersion").intValue(),
                    required(item.getTarget(), "week").intValue(), RoadmapCheckpointStatus.PASSED) ? 1 : 0;
            case PRONUNCIATION -> Math.toIntExact(Math.min(1,
                    pronunciationPracticeRepository.countPhonemePracticesSince(
                            studentId, shortValue(item.getTarget(), "phonemeId"), since)));
            case SPEAKING -> Math.toIntExact(Math.min(1,
                    speakingSessionRepository.countCompletedScenarioSince(
                            studentId, required(item.getTarget(), "scenarioId").intValue(), since)));
            case ASSIGNMENT -> assignmentSubmissionRepository.findByAssignmentIdAndStudentId(
                    longValue(item.getTarget(), "assignmentId"), studentId).isPresent() ? 1 : 0;
            case SKILL_EXERCISE -> skillExerciseAttemptRepository
                    .existsByExerciseIdAndStudentIdAndStatusAndSubmittedAtAfter(
                            longValue(item.getTarget(), "exerciseId"), studentId,
                            ExerciseAttemptStatus.SUBMITTED, since) ? 1 : 0;
        };
    }

    private int roadmapCompletedUnits(Long studentId, TodayPlanItem item, Map<String, Integer> roadmapDone) {
        JsonNode moduleType = item.getSourceSnapshot() == null ? null : item.getSourceSnapshot().get("moduleType");
        if (moduleType == null || moduleType.isNull()) {
            // Items made before roadmap days existed cover the whole module, whose done count the roadmap keeps.
            return roadmapDone == null
                    ? item.getCompletedUnits()
                    : roadmapDone.getOrDefault(textValue(item.getTarget(), "moduleKey"), item.getCompletedUnits());
        }
        List<Long> ids = longArray(item.getSourceSnapshot(), "contentItemIds");
        return roadmapContentCompletion.doneIds(studentId, moduleType.asText(), ids).size();
    }

    private int vocabularyCompletedUnits(Long studentId, TodayPlanItem item, LocalDateTime since) {
        long count = vocabularyProgressRepository.countPracticedVocabularyIdsSince(
                studentId, longArray(item.getSourceSnapshot(), "vocabularyIds"), since);
        return Math.toIntExact(Math.min(Integer.MAX_VALUE, count));
    }

    private Map<String, Integer> roadmapDoneCounts(RoadmapProgressResponse progress) {
        if (progress == null || progress.getMilestones() == null) return null;
        Map<String, Integer> done = new HashMap<>();
        for (RoadmapMilestone milestone : progress.getMilestones()) {
            if (milestone.getModules() == null) continue;
            for (RoadmapModule module : milestone.getModules()) {
                done.putIfAbsent(module.getModuleKey(), module.getDoneCount() == null ? 0 : module.getDoneCount());
            }
        }
        return done;
    }

    private List<Long> longArray(JsonNode root, String field) {
        JsonNode array = required(root, field);
        if (!array.isArray() || array.isEmpty()) {
            throw new IllegalStateException("Today Plan snapshot has no " + field);
        }
        List<Long> values = new ArrayList<>();
        array.forEach(node -> values.add(node.longValue()));
        return values;
    }

    private long longValue(JsonNode root, String field) {
        return required(root, field).longValue();
    }

    private short shortValue(JsonNode root, String field) {
        int value = required(root, field).intValue();
        if (value < 0 || value > Short.MAX_VALUE) {
            throw new IllegalStateException("Today Plan target is outside SMALLINT range: " + field);
        }
        return (short) value;
    }

    private String textValue(JsonNode root, String field) {
        return required(root, field).asText();
    }

    private JsonNode required(JsonNode root, String field) {
        JsonNode value = root == null ? null : root.get(field);
        if (value == null || value.isNull()) {
            throw new IllegalStateException("Today Plan target is missing " + field);
        }
        return value;
    }

    private TodayPlanItemStatus status(int completed, int total) {
        if (completed >= total) return TodayPlanItemStatus.COMPLETED;
        if (completed > 0) return TodayPlanItemStatus.IN_PROGRESS;
        return TodayPlanItemStatus.TODO;
    }

    private <T> T firstNonNull(T value, T fallback) {
        return value == null ? fallback : value;
    }
}
