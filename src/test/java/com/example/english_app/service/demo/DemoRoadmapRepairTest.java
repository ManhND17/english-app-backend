package com.example.english_app.service.demo;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.service.adaptive.roadmap.RoadmapContentSnapshotService;
import com.example.english_app.service.demo.DemoCatalog.Exercise;
import com.example.english_app.service.demo.DemoCatalog.Item;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DemoRoadmapRepairTest {

    private static final DemoCatalog CATALOG = new DemoCatalog(
            Map.of(CefrLevel.A2, List.of(1L, 2L, 3L, 4L)),
            Map.of(CefrLevel.A2, List.of(exercise(10), exercise(11))),
            List.of(),
            Map.of());

    @Test
    void deletedWordsAreSwappedForUnusedWordsOfTheSameLevel() {
        RoadmapModule words = module(RoadmapContentSnapshotService.VOCABULARY, List.of(1L, 99L));
        RoadmapResponse roadmap = roadmap(words);

        List<RoadmapModule> changed = DemoRoadmapRepair.replaceUnavailable(roadmap, CATALOG);

        assertThat(changed).containsExactly(words);
        assertThat(words.getContentItemIds()).containsExactly(1L, 2L);
        assertThat(words.getDays().getFirst().getContentItemIds()).containsExactly(1L, 2L);
    }

    @Test
    void unpublishedExerciseIsSwappedForAnotherOfTheSameSkill() {
        RoadmapModule reading = module(RoadmapContentSnapshotService.READING, List.of(10L, 77L));

        DemoRoadmapRepair.replaceUnavailable(roadmap(reading), CATALOG);

        assertThat(reading.getContentItemIds()).containsExactly(10L, 11L);
    }

    @Test
    void roadmapWithOnlyAvailableContentIsLeftAlone() {
        RoadmapModule words = module(RoadmapContentSnapshotService.VOCABULARY, List.of(3L, 4L));

        assertThat(DemoRoadmapRepair.replaceUnavailable(roadmap(words), CATALOG)).isEmpty();
        assertThat(words.getContentItemIds()).containsExactly(3L, 4L);
    }

    private static Exercise exercise(long id) {
        return new Exercise(id, RoadmapContentSnapshotService.READING, CefrLevel.A2, 1, "t", null, null,
                List.of(new Item(id * 100, "MCQ", "a", List.of("a", "b"))));
    }

    private static RoadmapModule module(String type, List<Long> ids) {
        return RoadmapModule.builder().type(type).cefrLevel("A2").contentItemIds(ids)
                .days(List.of(RoadmapModuleDay.builder().dayNumber(1).contentItemIds(ids).build())).build();
    }

    private static RoadmapResponse roadmap(RoadmapModule module) {
        RoadmapResponse roadmap = new RoadmapResponse();
        roadmap.setCefrLevel("A2");
        roadmap.setMilestones(List.of(RoadmapMilestone.builder().weekNumber(1).modules(List.of(module)).build()));
        return roadmap;
    }
}
