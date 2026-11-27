package com.example.english_app.dto.request.course;

import com.example.english_app.entity.enums.CourseStudentStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateCourseStudentStatusRequest {
    @NotNull(message = "Status is required")
    private CourseStudentStatus status;
}
