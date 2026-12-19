package com.example.english_app.service.demo;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DemoRoadmapFinisherTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    @Test
    void historyEndsYesterdaySoTheStudentCanStillStudyToday() {
        List<LocalDate> dates = DemoRoadmapFinisher.schedule(10, TODAY.minusDays(40), TODAY);

        assertThat(dates).hasSize(10).isSorted();
        assertThat(dates.getLast()).isEqualTo(TODAY.minusDays(1));
        assertThat(dates.getFirst()).isAfterOrEqualTo(TODAY.minusDays(40));
    }

    @Test
    void studyDaysShareDatesWhenTheRoadmapIsRecent() {
        List<LocalDate> dates = DemoRoadmapFinisher.schedule(30, TODAY.minusDays(5), TODAY);

        assertThat(dates).hasSize(30).isSorted();
        assertThat(dates.getFirst()).isEqualTo(TODAY.minusDays(5));
        assertThat(dates.getLast()).isEqualTo(TODAY.minusDays(1));
        assertThat(dates.stream().distinct().count()).isEqualTo(5);
    }

    @Test
    void roadmapMadeTodayIsFinishedToday() {
        assertThat(DemoRoadmapFinisher.schedule(4, TODAY, TODAY)).containsOnly(TODAY);
    }
}
