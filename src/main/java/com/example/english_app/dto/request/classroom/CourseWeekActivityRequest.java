package com.example.english_app.dto.request.classroom;

import com.example.english_app.entity.enums.CourseActivityType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWeekActivityRequest {

    @NotNull(message = "Day of week is required")
    @Min(value = 1, message = "Day of week must be between 1 (Monday) and 7 (Sunday)")
    @Max(value = 7, message = "Day of week must be between 1 (Monday) and 7 (Sunday)")
    private Short dayOfWeek;

    @NotNull(message = "Activity type is required")
    private CourseActivityType activityType;

    private Long refId;

    private List<Long> vocabularyIds;

    private Long grammarPointId;

    private List<Long> materialIds;

    @NotBlank(message = "Title is required")
    private String title;

    private String note;

    private LocalDateTime customDeadlineAt;

    private LocalTime liveStartsAt;

    private Short liveDurationMinutes;

    private String liveMeetingUrl;

    private String liveRecordingUrl;

    private String rescheduleReason;

    @Builder.Default
    private Short sortOrder = 0;
}

