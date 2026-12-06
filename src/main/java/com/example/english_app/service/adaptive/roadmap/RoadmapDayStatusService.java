package com.example.english_app.service.adaptive.roadmap;

import com.example.english_app.config.AdaptiveRoadmapProperties;
import com.example.english_app.dto.response.roadmap.RoadmapDayStatus;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.repository.adaptive.TodayPlanItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class RoadmapDayStatusService {

    private final TodayPlanItemRepository itemRepository;
    private final AdaptiveRoadmapProperties properties;

    /** Empty when the learner is on no roadmap day (roadmap done, or waiting for a stage checkpoint). */
    @Transactional(readOnly = true)
    public Optional<RoadmapDayStatus> current(Long studentId, RoadmapProgressResponse progress, LocalDate today) {
        if (progress == null || progress.getCurrentWeek() == null || progress.getCurrentDay() == null) {
            return Optional.empty();
        }
        TodayPlanItemRepository.RoadmapDayActivity activity = itemRepository.roadmapDayActivity(studentId,
                progress.getRoadmapVersion(), progress.getCurrentWeek(), progress.getCurrentDay(), today);
        LocalDate since = activity == null ? null : activity.getFirstPlannedOn();
        int workedDays = activity == null || activity.getWorkedDays() == null
                ? 0
                : Math.toIntExact(activity.getWorkedDays());
        int calendarDays = since == null ? 0 : Math.toIntExact(ChronoUnit.DAYS.between(since, today) + 1);
        return Optional.of(new RoadmapDayStatus(progress.getCurrentWeek(), progress.getCurrentDay(), since,
                calendarDays, workedDays, workedDays >= properties.getStallDays()));
    }
}
