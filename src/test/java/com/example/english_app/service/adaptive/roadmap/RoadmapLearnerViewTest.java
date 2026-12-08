package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.dto.response.roadmap.RoadmapStageDay;
import com.example.english_app.dto.response.roadmap.RoadmapUnlockCondition;
import com.example.english_app.entity.enums.RoadmapItemStatus;
import com.example.english_app.entity.enums.RoadmapUnlockReason;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RoadmapLearnerViewTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final RoadmapLearnerView view = new RoadmapLearnerView(objectMapper);

    private RoadmapProgressResponse progress() {
        RoadmapModuleDay day = RoadmapModuleDay.builder().dayNumber(2).contentItemIds(List.of(1L, 2L))
                .remainingContentItemIds(List.of(2L)).doneCount(1).completed(false).build();
        RoadmapModule module = RoadmapModule.builder().type("VOCABULARY").title("Từ vựng: Gia đình")
                .moduleKey("VOCABULARY:5").contentItemIds(List.of(1L, 2L, 3L, 4L)).itemCount(4)
                .status(RoadmapItemStatus.IN_PROGRESS).completed(false).accessible(true)
                .doneCount(1).totalCount(4).progressPercent(25.0)
                .completedAt(LocalDateTime.of(2026, 12, 7, 9, 0)).days(List.of(day)).build();
        RoadmapModule locked = RoadmapModule.builder().type("SPEAKING").moduleKey("SPEAKING:5")
                .status(RoadmapItemStatus.LOCKED).accessible(false)
                .unlockCondition(new RoadmapUnlockCondition(RoadmapUnlockReason.PREVIOUS_WEEK_REQUIRED, 1)).build();
        RoadmapMilestone stage = RoadmapMilestone.builder().weekNumber(2).title("Gia đình")
                .status(RoadmapItemStatus.IN_PROGRESS).completed(false).accessible(true).progressPercent(25.0)
                .currentDay(2)
                .days(List.of(RoadmapStageDay.builder().dayNumber(2).totalCount(2).doneCount(1).build()))
                .modules(List.of(module, locked)).build();
        return RoadmapProgressResponse.builder().roadmapVersion(3).schemaVersion(4)
                .status(RoadmapItemStatus.IN_PROGRESS).currentWeek(2).currentDay(2).totalWeeks(7)
                .totalModules(8).completedModules(2).percentCompleted(25.0).currentModuleKey("VOCABULARY:5")
                .milestones(List.of(stage)).build();
    }

    @Test
    void theLearnersCopyHasNoStudyDaysAtAnyLevel() throws Exception {
        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsBytes(view.of(progress())));

        assertThat(json.has("currentDay")).isFalse();
        JsonNode stage = json.path("milestones").get(0);
        assertThat(stage.has("currentDay")).isFalse();
        assertThat(stage.has("days")).isFalse();
        JsonNode module = stage.path("modules").get(0);
        assertThat(module.has("days")).isFalse();
        assertThat(json.toString()).doesNotContain("remainingContentItemIds", "dayNumber");
    }

    @Test
    void theLearnersCopyKeepsTheStageAndModuleProgress() {
        RoadmapProgressResponse copy = view.of(progress());

        assertThat(copy.getCurrentWeek()).isEqualTo(2);
        assertThat(copy.getCurrentModuleKey()).isEqualTo("VOCABULARY:5");
        assertThat(copy.getPercentCompleted()).isEqualTo(25.0);
        RoadmapMilestone stage = copy.getMilestones().getFirst();
        assertThat(stage.getTitle()).isEqualTo("Gia đình");
        assertThat(stage.getAccessible()).isTrue();
        RoadmapModule module = stage.getModules().getFirst();
        assertThat(module.getContentItemIds()).containsExactly(1L, 2L, 3L, 4L);
        assertThat(module.getDoneCount()).isEqualTo(1);
        assertThat(module.getTotalCount()).isEqualTo(4);
        assertThat(module.getCompletedAt()).isEqualTo(LocalDateTime.of(2026, 12, 7, 9, 0));
        RoadmapModule locked = stage.getModules().get(1);
        assertThat(locked.getAccessible()).isFalse();
        assertThat(locked.getUnlockCondition().getReasonCode()).isEqualTo(RoadmapUnlockReason.PREVIOUS_WEEK_REQUIRED);
        assertThat(locked.getUnlockCondition().getPrerequisiteWeek()).isEqualTo(1);
    }

    @Test
    void theOriginalKeepsItsDaysForTodayPlanAndTheAdminWeb() {
        RoadmapProgressResponse original = progress();

        view.of(original);

        assertThat(original.getCurrentDay()).isEqualTo(2);
        assertThat(original.getMilestones().getFirst().getDays()).hasSize(1);
        assertThat(original.getMilestones().getFirst().getModules().getFirst().getDays()).hasSize(1);
    }

    @Test
    void theStoredRoadmapCopyAlsoLosesItsDays() {
        RoadmapModule module = RoadmapModule.builder().type("VOCABULARY").moduleKey("VOCABULARY:5")
                .days(List.of(RoadmapModuleDay.builder().dayNumber(1).contentItemIds(List.of(1L)).build())).build();
        RoadmapResponse roadmap = RoadmapResponse.builder().totalWeeks(1).milestones(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(module)).build())).build();

        RoadmapResponse copy = view.of(roadmap);

        assertThat(copy.getMilestones().getFirst().getModules().getFirst().getDays()).isNull();
        assertThat(copy.getTotalWeeks()).isEqualTo(1);
        assertThat(roadmap.getMilestones().getFirst().getModules().getFirst().getDays()).hasSize(1);
    }
}
