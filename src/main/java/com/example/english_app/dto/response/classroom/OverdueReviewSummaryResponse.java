package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CourseReviewPeriodType;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OverdueReviewSummaryResponse {

    private Long reviewId;
    private Long courseId;
    private String courseName;
    private Long teacherId;
    private String teacherName;
    private String teacherEmail;
    private Long studentId;
    private String studentName;
    private CourseReviewPeriodType periodType;
    private Integer periodIndex;
    private LocalDateTime dueAt;
    private Long daysOverdue;
}
