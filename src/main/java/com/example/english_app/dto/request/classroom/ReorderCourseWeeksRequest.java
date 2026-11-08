package com.example.english_app.dto.request.classroom;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReorderCourseWeeksRequest {

    @NotEmpty(message = "Week IDs are required")
    private List<@NotNull(message = "Week ID must not be null") Long> weekIds;
}

