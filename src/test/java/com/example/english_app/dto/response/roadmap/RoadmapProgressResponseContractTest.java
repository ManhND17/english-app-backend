package com.example.english_app.dto.response.roadmap;

import com.example.english_app.entity.enums.RoadmapCheckpointState;
import com.example.english_app.entity.enums.RoadmapItemStatus;
import com.example.english_app.entity.enums.RoadmapUnlockReason;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RoadmapProgressResponseContractTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void serializesStableWeeklyMobileContract() throws Exception {
        RoadmapModule module = RoadmapModule.builder()
                .moduleKey("VOCABULARY:12")
                .type("VOCABULARY")
                .status(RoadmapItemStatus.IN_PROGRESS)
                .completed(false)
                .accessible(true)
                .doneCount(5)
                .totalCount(10)
                .progressPercent(50.0)
                .build();
        RoadmapMilestone week = RoadmapMilestone.builder()
                .weekNumber(2)
                .status(RoadmapItemStatus.IN_PROGRESS)
                .completed(false)
                .accessible(true)
                .progressPercent(50.0)
                .modules(List.of(module))
                .build();
        RoadmapProgressResponse response = RoadmapProgressResponse.builder()
                .schemaVersion(2)
                .roadmapVersion(3)
                .status(RoadmapItemStatus.IN_PROGRESS)
                .completed(false)
                .currentCefrLevel("A2")
                .targetCefrLevel("B1")
                .currentWeek(2)
                .currentModuleKey(module.getModuleKey())
                .milestones(List.of(week))
                .build();

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsBytes(response));

        assertThat(json.path("schemaVersion").asInt()).isEqualTo(2);
        assertThat(json.path("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(json.path("isCompleted").asBoolean()).isFalse();
        assertThat(json.path("currentModuleKey").asText()).isEqualTo(module.getModuleKey());
        assertThat(json.has("currentDayKey")).isFalse();
        JsonNode weekJson = json.path("milestones").get(0);
        assertThat(weekJson.has("days")).isFalse();
        assertThat(weekJson.path("isAccessible").asBoolean()).isTrue();
        JsonNode moduleJson = weekJson.path("modules").get(0);
        assertThat(moduleJson.path("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(moduleJson.path("isCompleted").asBoolean()).isFalse();
        assertThat(moduleJson.path("isAccessible").asBoolean()).isTrue();
        assertThat(moduleJson.has("completed")).isFalse();
        assertThat(moduleJson.has("accessible")).isFalse();
        assertThat(weekJson.has("checkpoint")).isFalse();
    }

    @Test
    void serializesDaysAndTheStageCheckpoint() throws Exception {
        RoadmapModule module = RoadmapModule.builder()
                .moduleKey("VOCABULARY:12")
                .type("VOCABULARY")
                .days(List.of(RoadmapModuleDay.builder().dayNumber(3).contentItemIds(List.of(1L, 2L))
                        .doneCount(1).completed(false).remainingContentItemIds(List.of(2L)).build()))
                .build();
        RoadmapMilestone stage = RoadmapMilestone.builder()
                .weekNumber(1)
                .modules(List.of(module))
                .checkpoint(RoadmapCheckpointInfo.builder().state(RoadmapCheckpointState.AVAILABLE)
                        .questionCount(10).passPercent(70).attempts(1).bestScorePercent(60).build())
                .unlockCondition(RoadmapUnlockCondition.builder()
                        .reasonCode(RoadmapUnlockReason.CHECKPOINT_REQUIRED).prerequisiteWeek(1).build())
                .build();
        RoadmapProgressResponse response = RoadmapProgressResponse.builder()
                .currentWeek(1)
                .pendingCheckpointWeek(1)
                .milestones(List.of(stage))
                .build();

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsBytes(response));

        assertThat(json.path("pendingCheckpointWeek").asInt()).isEqualTo(1);
        assertThat(json.has("currentDay")).isTrue();
        JsonNode checkpoint = json.path("milestones").get(0).path("checkpoint");
        assertThat(checkpoint.path("state").asText()).isEqualTo("AVAILABLE");
        assertThat(checkpoint.path("questionCount").asInt()).isEqualTo(10);
        assertThat(checkpoint.path("passPercent").asInt()).isEqualTo(70);
        assertThat(checkpoint.path("attempts").asInt()).isEqualTo(1);
        assertThat(checkpoint.path("bestScorePercent").asInt()).isEqualTo(60);
        assertThat(json.path("milestones").get(0).path("unlockCondition").path("reasonCode").asText())
                .isEqualTo("CHECKPOINT_REQUIRED");
        JsonNode day = json.path("milestones").get(0).path("modules").get(0).path("days").get(0);
        assertThat(day.path("isCompleted").asBoolean()).isFalse();
        assertThat(day.path("remainingContentItemIds").get(0).asLong()).isEqualTo(2L);
    }
}
