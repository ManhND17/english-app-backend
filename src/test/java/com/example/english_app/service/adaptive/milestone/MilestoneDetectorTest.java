package com.example.english_app.service.adaptive.milestone;

import com.example.english_app.entity.enums.LearningEventType;
import com.example.english_app.entity.enums.MilestoneType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MilestoneDetectorTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final MilestoneDetector detector = new MilestoneDetector(mapper);

    @Test
    void detectsEveryCrossedThresholdSoDeployBackfillIsSafe() {
        var result = detector.detectState(14, 50, List.of(
                new MilestoneDetector.SkillMastery("VOCABULARY", new BigDecimal("80.00"))));

        assertThat(result).extracting(candidate -> candidate.type() + ":" + candidate.key())
                .containsExactly(
                        "STREAK:7", "STREAK:14",
                        "ACTIVITY_COUNT:10", "ACTIVITY_COUNT:50",
                        "SKILL_MASTERY:VOCABULARY:60", "SKILL_MASTERY:VOCABULARY:80");
    }

    @Test
    void roadmapEventProducesOneStableVersionedMilestone() {
        var payload = mapper.createObjectNode()
                .put("roadmapVersion", 3)
                .put("weekNumber", 2)
                .put("moduleKey", "VOCABULARY:42");

        var result = detector.detectRoadmap(LearningEventType.ROADMAP_MODULE_COMPLETED, payload);

        assertThat(result.type()).isEqualTo(MilestoneType.ROADMAP_MODULE);
        assertThat(result.key()).isEqualTo("3:VOCABULARY:42");
        assertThat(result.payload().path("weekNumber").asInt()).isEqualTo(2);
    }

    @Test
    void roadmapEventWithVersionZeroProducesValidMilestone() {
        var payload = mapper.createObjectNode()
                .put("roadmapVersion", 0)
                .put("weekNumber", 1)
                .put("moduleKey", "VOCABULARY:10");

        var result = detector.detectRoadmap(LearningEventType.ROADMAP_MODULE_COMPLETED, payload);

        assertThat(result.type()).isEqualTo(MilestoneType.ROADMAP_MODULE);
        assertThat(result.key()).isEqualTo("0:VOCABULARY:10");
        assertThat(result.payload().path("roadmapVersion").asInt()).isEqualTo(0);
    }

    @Test
    void negativeRoadmapVersionIsRejected() {
        var payload = mapper.createObjectNode()
                .put("roadmapVersion", -1)
                .put("weekNumber", 1)
                .put("moduleKey", "VOCABULARY:10");

        assertThatThrownBy(() -> detector.detectRoadmap(LearningEventType.ROADMAP_MODULE_COMPLETED, payload))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("roadmapVersion");
    }

    @Test
    void malformedRoadmapPayloadFailsTheEventInsteadOfCreatingCorruptData() {
        assertThatThrownBy(() -> detector.detectRoadmap(
                LearningEventType.ROADMAP_WEEK_COMPLETED,
                mapper.createObjectNode().put("roadmapVersion", 2)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("weekNumber");
    }
}
