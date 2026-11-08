package com.example.english_app.dto.request.classroom;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
public class CourseRequest {
    @NotBlank(message = "Course name is required")
    private String name;

    @NotNull(message = "Teacher ID is required")
    private Long teacherId;

    private String description;
    
    private CefrLevel cefrTarget;

    /** Lowest plan a student needs to join; default PREMIUM. */
    private PlanName requiredPlan;

    @Min(value = 1, message = "Sĩ số tối đa phải từ 1 trở lên")
    @Max(value = 500, message = "Sĩ số tối đa không vượt quá 500")
    @Builder.Default
    private Short maxStudents = 30;

    private CourseStatus status;

    private LocalDate enrollmentOpenAt;

    private LocalDate enrollmentCloseAt;
    
    private LocalDate startDate;
    
    private LocalDate endDate;
    
    @Builder.Default
    private Boolean isActive = true;
}
