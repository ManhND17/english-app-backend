package com.example.english_app.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActiveAssignmentResponse {
    private Long assignmentId;
    private Long courseId;
    private String title;
    private Integer done;
    private Integer total;
}
