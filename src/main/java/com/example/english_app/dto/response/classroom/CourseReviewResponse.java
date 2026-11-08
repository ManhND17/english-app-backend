package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CourseReviewPeriodType;
import com.example.english_app.entity.enums.CourseReviewStatus;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseReviewResponse {

    private Long id;
    private Long courseId;
    private String courseName;
    private Long studentId;
    private String studentName;
    private String studentEmail;
    private String studentAvatarUrl;
    private CourseReviewPeriodType periodType;
    private Integer periodIndex;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private LocalDateTime dueAt;
    private CourseReviewStatus status;
    private Integer overallRating;
    private Map<String, Integer> skillRatings;
    private String commentText;
    private String commentAudioUrl;
    private Map<String, Object> statsSnapshot;
    private boolean aiDraft;
    private Long reviewerId;
    private String reviewerName;
    private LocalDateTime publishedAt;
    private LocalDateTime overdueNotifiedAt;
    private Long daysRemaining;
    private boolean overdue;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
