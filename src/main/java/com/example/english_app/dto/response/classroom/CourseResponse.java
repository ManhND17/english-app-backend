package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
public class CourseResponse {
    private Long id;
    private String name;
    private CourseTeacherResponse teacher;
    private String description;
    private CefrLevel cefrTarget;
    /** Lowest plan a student needs to join; higher plans may join too. */
    private PlanName requiredPlan;
    private Short maxStudents;
    private CourseStatus status;
    private LocalDate enrollmentOpenAt;
    private LocalDate enrollmentCloseAt;
    private LocalDate startDate;
    private LocalDate endDate;
    private Boolean isActive;
    private String shortDescription;
    private String thumbnailUrl;
    private Boolean isFeatured;
    private Short featuredOrder;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
