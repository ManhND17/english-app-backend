package com.example.english_app.service.demo;

import com.example.english_app.dto.response.roadmap.RoadmapMilestone;
import com.example.english_app.dto.response.roadmap.RoadmapModule;
import com.example.english_app.dto.response.roadmap.RoadmapModuleDay;
import com.example.english_app.dto.response.roadmap.RoadmapResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class DemoShowcaseLearnerTest {

    private static RoadmapModule module(String type, List<Long> ids, List<RoadmapModuleDay> days) {
        return RoadmapModule.builder().type(type).moduleKey(type + ids).contentItemIds(ids).itemCount(ids.size())
                .days(days).build();
    }

    private static RoadmapModuleDay day(int number, Long... ids) {
        return RoadmapModuleDay.builder().dayNumber(number).contentItemIds(List.of(ids)).build();
    }

    @Test
    void withoutASecondRoadmapOnlyTheFirstRoadmapIsStudied() {
        RoadmapResponse first = RoadmapResponse.builder().milestones(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(
                        module("VOCABULARY", List.of(1L, 2L), List.of(day(1, 1L), day(2, 2L))))).build())).build();
        RoadmapResponse second = RoadmapResponse.builder().milestones(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(
                        module("READING", List.of(5L), List.of(day(1, 5L))))).build())).build();

        assertThat(DemoShowcaseLearner.studyDayCount(first, null, 0.35)).isEqualTo(2);
        assertThat(DemoShowcaseLearner.studyDayCount(first, second, 0.35)).isEqualTo(3);
    }

    @Test
    void studyDaysFollowStagesInOrderAndGroupModulesByTheirPlannedDay() {
        RoadmapResponse roadmap = RoadmapResponse.builder().milestones(List.of(
                RoadmapMilestone.builder().weekNumber(1).modules(List.of(
                        module("VOCABULARY", List.of(1L, 2L, 3L), List.of(day(1, 1L, 2L), day(2, 3L))),
                        module("READING", List.of(10L), List.of(day(2, 10L))))).build(),
                RoadmapMilestone.builder().weekNumber(2).modules(List.of(
                        module("SPEAKING", List.of(7L), null))).build())).build();

        List<DemoShowcaseLearner.StudyDay> days = DemoShowcaseLearner.studyDays(1, roadmap);

        assertThat(days).extracting(DemoShowcaseLearner.StudyDay::stage).containsExactly(1, 1, 2);
        assertThat(days).extracting(DemoShowcaseLearner.StudyDay::day).containsExactly(1, 2, 1);
        assertThat(days.get(1).items()).extracting(DemoShowcaseLearner.Item::type)
                .containsExactly("VOCABULARY", "READING");
        assertThat(days.get(2).items()).extracting(DemoShowcaseLearner.Item::id).containsExactly(7L);
    }

    @Test
    void studyCalendarHasExactlyTheStudyDaysAndAnUnbrokenStreakUpToToday() {
        int studyDays = 90;
        int span = DemoShowcaseLearner.calendarSpan(studyDays);

        boolean[] active = DemoShowcaseLearner.studyCalendar(span, studyDays, new Random(7));

        assertThat(active).hasSize(span);
        assertThat(java.util.stream.IntStream.range(0, span).filter(i -> active[i]).count())
                .isGreaterThanOrEqualTo(studyDays);
        assertThat(active[0]).isTrue();
        for (int i = span - 24; i < span; i++) assertThat(active[i]).isTrue();
    }

    @Test
    void theSecondRoadmapAlwaysGetsAtLeastOneDay() {
        assertThat(DemoShowcaseLearner.secondStageDays(63, 0.35)).isEqualTo(23);
        assertThat(DemoShowcaseLearner.secondStageDays(1, 0.01)).isEqualTo(1);
    }
}
