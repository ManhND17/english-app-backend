package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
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
public class AvailableCourseResponse {
    private Long id;
    private String name;
    private String description;
    private CefrLevel cefrTarget;
    private PlanName requiredPlan;
    private CourseStatus status;
    private CourseTeacherResponse teacher;
    private Integer maxStudents;
    private Long activeStudents;
    private Long seatsLeft;
    private boolean full;
    private String badgeLabel;
    private boolean canRequest;
    private LocalDate enrollmentOpenAt;
    private LocalDate enrollmentCloseAt;
    private LocalDate startDate;
    private LocalDate endDate;
    private String requestStatus;
    private Long requestId;
    private String decisionNote;
    private LocalDateTime requestedAt;
}

