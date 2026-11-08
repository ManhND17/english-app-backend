package com.example.english_app.dto.request.classroom;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SuggestCourseWeekRequest {
    private Short weekNumber;
    @NotNull(message = "Start date is required")
    private LocalDate startDate;
    private String title;
    private String goal;
    private Long topicId;
}
