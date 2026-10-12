package com.example.english_app.service.adaptive.progress;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.adaptive.ProgressHistoryResponse;
import com.example.english_app.entity.adaptive.LearnerProgressSnapshot;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProgressSnapshotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Day-by-day progress for charts (F6); days without study carry the previous mastery forward. */
@Service
@RequiredArgsConstructor
public class ProgressHistoryService {

    static final String DEFAULT_RANGE = "30d";
    private static final Map<String, Integer> RANGES = Map.of("7d", 7, "30d", 30, "90d", 90);

    private final LearnerProgressSnapshotRepository snapshotRepository;
    private final ProgressSnapshotWriter snapshotWriter;

    @Transactional(readOnly = true)
    public ProgressHistoryResponse history(Long studentId, String requestedRange) {
        String range = requestedRange == null ? DEFAULT_RANGE : requestedRange;
        Integer days = RANGES.get(range);
        if (days == null) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        LocalDate from = today.minusDays(days - 1L);
        Map<LocalDate, LearnerProgressSnapshot> byDate = snapshotRepository
                .findByStudentIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(studentId, from, today).stream()
                .collect(Collectors.toMap(LearnerProgressSnapshot::getSnapshotDate, Function.identity()));

        // Values shown on the first days of the range when the student did not study then.
        LearnerProgressSnapshot latest = snapshotRepository
                .findFirstByStudentIdAndSnapshotDateLessThanEqualOrderBySnapshotDateDesc(studentId, from.minusDays(1))
                .orElse(null);
        List<ProgressHistoryResponse.Day> result = new ArrayList<>(days);
        for (LocalDate date = from; !date.isAfter(today); date = date.plusDays(1)) {
            LearnerProgressSnapshot snapshot = byDate.get(date);
            if (snapshot != null) latest = snapshot;
            result.add(day(date, snapshot, latest));
        }
        return ProgressHistoryResponse.builder()
                .range(range)
                .timezone(AppTimeZone.ID)
                .days(result)
                .build();
    }

    private ProgressHistoryResponse.Day day(LocalDate date, LearnerProgressSnapshot ofDay,
            LearnerProgressSnapshot latest) {
        int seconds = ofDay == null ? 0 : ofDay.getMeasuredSeconds() + ofDay.getEstimatedSeconds();
        return new ProgressHistoryResponse.Day(
                date,
                ofDay != null,
                seconds / 60,
                ofDay == null ? 0 : ofDay.getActivityCount(),
                latest == null ? null : latest.getOverallMastery(),
                latest == null ? Map.of() : mastery(latest));
    }

    private Map<String, BigDecimal> mastery(LearnerProgressSnapshot snapshot) {
        Map<String, BigDecimal> mastery = new LinkedHashMap<>();
        snapshotWriter.readSkills(snapshot).forEach((skill, point) -> {
            if (point.mastery() != null) mastery.put(skill, point.mastery());
        });
        return mastery;
    }
}
