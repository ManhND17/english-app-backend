package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CourseWeekStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWeekResponse {
    private Long id;
    private Long classId;
    private Short weekNumber;
    private LocalDate startDate;
    private String title;
    private String goal;
    private CourseWeekStatus status;
    private LocalDateTime publishedAt;
    private Long createdBy;
    private int activityCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

