package com.example.english_app.dto.response.classroom;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;


@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseTeacherResponse {
    private Long id;
    private String fullName;
    private String email;
    private String avatarUrl;
}
