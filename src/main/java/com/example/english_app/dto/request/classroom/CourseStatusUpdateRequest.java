package com.example.english_app.dto.request.classroom;

import com.example.english_app.entity.enums.CourseStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseStatusUpdateRequest {

    @NotNull(message = "Status is required")
    private CourseStatus status;
}

