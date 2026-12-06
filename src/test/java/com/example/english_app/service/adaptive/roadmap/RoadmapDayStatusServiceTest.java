package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapDayStatus;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.repository.adaptive.TodayPlanItemRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoadmapDayStatusServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);

    private final TodayPlanItemRepository items = mock(TodayPlanItemRepository.class);
    private final RoadmapDayStatusService service = new RoadmapDayStatusService(items, new AdaptiveRoadmapProperties());

    @Test
    void aDayWorkedOnTwoEarlierDatesWithoutFinishingIsStalled() {
        when(items.roadmapDayActivity(7L, 1, 2, 3, TODAY)).thenReturn(activity(TODAY.minusDays(3), 2));

        RoadmapDayStatus status = service.current(7L, progress(), TODAY).orElseThrow();

        assertThat(status.week()).isEqualTo(2);
        assertThat(status.day()).isEqualTo(3);
        assertThat(status.since()).isEqualTo(TODAY.minusDays(3));
        assertThat(status.calendarDays()).isEqualTo(4);
        assertThat(status.stalled()).isTrue();
    }

    @Test
    void oneEarlierDateOfWorkIsNotAStall() {
        when(items.roadmapDayActivity(7L, 1, 2, 3, TODAY)).thenReturn(activity(TODAY.minusDays(1), 1));

        assertThat(service.current(7L, progress(), TODAY).orElseThrow().stalled()).isFalse();
    }

    @Test
    void aDayNeverOfferedYetHasNoStartDate() {
        RoadmapDayStatus status = service.current(7L, progress(), TODAY).orElseThrow();

        assertThat(status.since()).isNull();
        assertThat(status.calendarDays()).isZero();
        assertThat(status.stalled()).isFalse();
    }

    @Test
    void noCurrentDayHasNoStatus() {
        assertThat(service.current(7L, RoadmapProgressResponse.builder().currentWeek(1).build(), TODAY)).isEmpty();
    }

    private static RoadmapProgressResponse progress() {
        return RoadmapProgressResponse.builder().roadmapVersion(1).currentWeek(2).currentDay(3).build();
    }

    private static TodayPlanItemRepository.RoadmapDayActivity activity(LocalDate first, long worked) {
        return new TodayPlanItemRepository.RoadmapDayActivity() {
            @Override public LocalDate getFirstPlannedOn() { return first; }
            @Override public Long getWorkedDays() { return worked; }
        };
    }
}
