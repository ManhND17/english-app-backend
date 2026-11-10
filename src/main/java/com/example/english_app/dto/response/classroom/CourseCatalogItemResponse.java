package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseCtaAction;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** Promotional card of a course for the student "explore" screen. Teaser data only: no email, lessons or live links. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseCatalogItemResponse {
    private Long id;
    private String name;
    private String shortDescription;
    private String thumbnailUrl;
    private CefrLevel cefrTarget;
    private PlanName requiredPlan;
    private CourseStatus status;
    private boolean featured;
    private Teacher teacher;
    private LocalDate enrollmentOpenAt;
    private LocalDate enrollmentCloseAt;
    private LocalDate startDate;
    private LocalDate endDate;
    private Integer maxStudents;
    private Long seatsLeft;
    private boolean full;
    /** Whether the student's current plan covers {@link #requiredPlan}. */
    private boolean planEligible;
    /** Whether the course level is within one CEFR step of the student's level (a hint only, never blocks enrollment). */
    private boolean cefrMatch;
    /** NONE, PENDING, WAITLISTED, APPROVED, REJECTED or CANCELLED: the student's latest relevant request. */
    private String requestStatus;
    private Long requestId;
    private Cta cta;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Teacher {
        private Long id;
        private String fullName;
        private String avatarUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Cta {
        private CourseCtaAction action;
        /** Ready-to-display Vietnamese button text. */
        private String label;
    }
}
