package com.example.english_app.dto.response.classroom;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWeekProgressResponse {
    private Long weekId;
    private Short weekNumber;
    private List<StudentActivityProgress> studentProgressList;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StudentActivityProgress {
        private Long studentId;
        private String studentName;
        private String studentEmail;
        private List<ActivityStatusItem> activities;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActivityStatusItem {
        private Long activityId;
        private Long assignmentId;
        private String activityTitle;
        private Boolean submitted;
        private Boolean late;
        private BigDecimal score;
        private LocalDateTime submittedAt;
    }
}

