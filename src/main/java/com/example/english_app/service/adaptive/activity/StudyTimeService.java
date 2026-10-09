package com.example.english_app.service.adaptive.activity;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.adaptive.StudyDayResponse;
import com.example.english_app.dto.response.adaptive.StudyTimeResponse;
import com.example.english_app.entity.adaptive.StudentDailyActivity;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Read side of the study time written by {@link StudyTimeConsumer}. */
@Service
@RequiredArgsConstructor
public class StudyTimeService {

    public static final int DEFAULT_DAYS = 7;
    public static final int MAX_DAYS = 30;

    private final StudentDailyActivityRepository activityRepository;

    @Transactional(readOnly = true)
    public StudyTimeResponse getStudyTime(Long studentId, Integer requestedDays) {
        int days = requestedDays == null ? DEFAULT_DAYS : requestedDays;
        if (days < 1 || days > MAX_DAYS) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        LocalDate from = today.minusDays(days - 1L);
        Map<LocalDate, StudentDailyActivity> byDate = activityRepository
                .findByStudentIdAndActivityDateBetween(studentId, from, today).stream()
                .collect(Collectors.toMap(StudentDailyActivity::getActivityDate, Function.identity()));

        List<StudyDayResponse> result = new ArrayList<>(days);
        for (LocalDate date = from; !date.isAfter(today); date = date.plusDays(1)) {
            result.add(toDay(date, byDate.get(date)));
        }
        return StudyTimeResponse.builder()
                .timezone(AppTimeZone.ID)
                .today(result.getLast())
                .days(result)
                .build();
    }

    private StudyDayResponse toDay(LocalDate date, StudentDailyActivity activity) {
        int measured = activity == null ? 0 : activity.getMeasuredSeconds();
        int estimated = activity == null ? 0 : activity.getEstimatedSeconds();
        return StudyDayResponse.builder()
                .date(date)
                .measuredMinutes(measured / 60)
                .estimatedMinutes(estimated / 60)
                // From the summed seconds, so 30 s measured + 30 s estimated counts as one minute.
                .totalMinutes((measured + estimated) / 60)
                .activityCount(activity == null ? 0 : activity.getActivityCount())
                .build();
    }
}
