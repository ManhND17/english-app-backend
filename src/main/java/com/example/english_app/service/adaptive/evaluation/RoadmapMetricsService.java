package com.example.english_app.service.adaptive.evaluation;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.adaptive.evaluation.RoadmapMetricsResponse;
import com.example.english_app.repository.adaptive.RoadmapStageCheckpointRepository;
import com.example.english_app.repository.adaptive.TodayPlanItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RoadmapMetricsService {

    /** Earliest date when {@code from} is omitted: the whole history. */
    private static final LocalDate BEGINNING = LocalDate.of(2000, 1, 1);

    private final TodayPlanItemRepository itemRepository;
    private final RoadmapStageCheckpointRepository checkpointRepository;
    private final AdaptiveRoadmapProperties properties;

    @Transactional(readOnly = true)
    public RoadmapMetricsResponse metrics(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? BEGINNING : from;
        LocalDate end = to == null ? LocalDate.now(AppTimeZone.ZONE) : to;
        int stallDays = properties.getStallDays();
        List<RoadmapMetricsResponse.Day> days = itemRepository.roadmapDayMetrics(start, end, stallDays).stream()
                .map(row -> new RoadmapMetricsResponse.Day(row.getDayNumber(), count(row.getStarted()),
                        count(row.getFinished()), pct(row.getFinished(), row.getStarted()),
                        pct(row.getFinishedSameDay(), row.getStarted()), count(row.getStalled()),
                        round(row.getAvgCalendarDays())))
                .toList();
        TodayPlanItemRepository.RoadmapStageMetric stage = itemRepository.roadmapStageMetric(start, end);
        RoadmapStageCheckpointRepository.CheckpointMetric checkpoint = checkpointRepository.metric(start, end);
        return new RoadmapMetricsResponse(start, end, stallDays, days,
                new RoadmapMetricsResponse.Stages(stage == null ? 0 : count(stage.getCompletedStages()),
                        stage == null ? null : round(stage.getAvgCalendarDays()),
                        stage == null ? null : round(stage.getMedianCalendarDays())),
                new RoadmapMetricsResponse.Checkpoints(checkpoint == null ? 0 : count(checkpoint.getAttempts()),
                        checkpoint == null ? 0 : count(checkpoint.getPassed()),
                        checkpoint == null ? 0 : count(checkpoint.getStages()),
                        checkpoint == null ? null : pct(checkpoint.getPassed(), checkpoint.getAttempts()),
                        checkpoint == null ? null : round(checkpoint.getAvgScorePercent())));
    }

    private static long count(Long value) {
        return value == null ? 0 : value;
    }

    private static Double pct(Long part, Long whole) {
        if (whole == null || whole == 0) return null;
        return round(count(part) * 100.0 / whole);
    }

    private static Double round(Double value) {
        return value == null ? null : Math.round(value * 10) / 10.0;
    }
}
