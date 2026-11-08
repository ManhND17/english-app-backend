package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.PlanName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnrollmentRequestResponse {
    private Long id;
    private Long courseId;
    private String courseName;
    private PlanName courseRequiredPlan;
    private CefrLevel courseCefrTarget;
    private CourseStatus courseStatus;
    private Integer courseMaxStudents;
    private Long courseActiveStudents;
    private Long courseSeatsLeft;
    private String teacherName;
    private Long studentId;
    private String studentName;
    private String studentEmail;
    private String studentAvatarUrl;
    private PlanName studentCurrentPlan;
    private CefrLevel studentCefrLevel;
    private EnrollmentRequestStatus status;
    private String message;
    private String decisionNote;
    private Long decidedById;
    private String decidedByName;
    private LocalDateTime createdAt;
    private LocalDateTime decidedAt;
}

