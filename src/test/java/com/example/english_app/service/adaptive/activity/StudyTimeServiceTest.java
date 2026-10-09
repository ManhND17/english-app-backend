package com.example.english_app.service.adaptive.activity;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.adaptive.StudyTimeResponse;
import com.example.english_app.entity.adaptive.StudentDailyActivity;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.adaptive.StudentDailyActivityRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StudyTimeServiceTest {

    private final StudentDailyActivityRepository repository = mock(StudentDailyActivityRepository.class);
    private final StudyTimeService service = new StudyTimeService(repository);
    private final LocalDate today = LocalDate.now(AppTimeZone.ZONE);

    @Test
    void missingDaysAreZeroAndTodayIsTheLastDay() {
        when(repository.findByStudentIdAndActivityDateBetween(7L, today.minusDays(6), today)).thenReturn(List.of(
                activity(today, 1_100, 50, 4),
                activity(today.minusDays(2), 600, 0, 1)));

        StudyTimeResponse response = service.getStudyTime(7L, null);

        assertThat(response.getDays()).hasSize(7);
        assertThat(response.getDays().getFirst().getDate()).isEqualTo(today.minusDays(6));
        assertThat(response.getDays().get(4).getMeasuredMinutes()).isEqualTo(10);
        assertThat(response.getDays().get(5).getTotalMinutes()).isZero();
        assertThat(response.getToday().getDate()).isEqualTo(today);
        assertThat(response.getToday().getMeasuredMinutes()).isEqualTo(18);    // 1100 s
        assertThat(response.getToday().getEstimatedMinutes()).isZero();        // 50 s
        assertThat(response.getToday().getTotalMinutes()).isEqualTo(19);       // 1150 s
        assertThat(response.getToday().getActivityCount()).isEqualTo(4);
        assertThat(response.getTimezone()).isEqualTo("Asia/Ho_Chi_Minh");
    }

    @Test
    void dayRangeIsLimited() {
        assertThatThrownBy(() -> service.getStudyTime(7L, 0)).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> service.getStudyTime(7L, 31)).isInstanceOf(AppException.class);
    }

    @Test
    void jsonContractForMobile() throws Exception {
        when(repository.findByStudentIdAndActivityDateBetween(7L, today, today))
                .thenReturn(List.of(activity(today, 120, 60, 2)));

        JsonNode json = new ObjectMapper().findAndRegisterModules().valueToTree(service.getStudyTime(7L, 1));

        assertThat(json.fieldNames()).toIterable().containsExactlyInAnyOrder("timezone", "today", "days");
        assertThat(json.path("today").fieldNames()).toIterable().containsExactlyInAnyOrder(
                "date", "measuredMinutes", "estimatedMinutes", "totalMinutes", "activityCount");
        assertThat(json.path("today").path("totalMinutes").asInt()).isEqualTo(3);
    }

    private StudentDailyActivity activity(LocalDate date, int measured, int estimated, int count) {
        return StudentDailyActivity.builder().studentId(7L).activityDate(date)
                .measuredSeconds(measured).estimatedSeconds(estimated).activityCount(count).build();
    }
}
