package com.example.english_app.dto.request.classroom;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplyLiveScheduleRequest {

    @NotNull(message = "Day of week is required")
    @Min(value = 1, message = "Day of week must be between 1 (Monday) and 7 (Sunday)")
    @Max(value = 7, message = "Day of week must be between 1 (Monday) and 7 (Sunday)")
    private Short dayOfWeek;

    @NotNull(message = "Start time is required")
    private LocalTime liveStartsAt;

    @NotNull(message = "Duration is required")
    @Min(value = 1, message = "Duration must be at least 1 minute")
    @Max(value = 300, message = "Duration cannot exceed 300 minutes")
    private Short liveDurationMinutes;

    @NotBlank(message = "Meeting URL is required")
    private String liveMeetingUrl;

    @NotBlank(message = "Title is required")
    private String title;

    private String note;

    /** Optional: if provided, only apply to these weeks. If null or empty, applies to all non-ended weeks. */
    private List<Long> weekIds;
}
