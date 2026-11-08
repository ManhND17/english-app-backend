package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssignmentExtensionResponse {
    private Long id;
    private Long assignmentId;
    private String assignmentTitle;
    private Long courseId;
    private String courseName;
    private Long studentId;
    private String studentName;
    private String studentEmail;
    private String studentAvatarUrl;
    private LocalDateTime originalDeadline;
    private LocalDateTime requestedDeadline;
    private String reason;
    private AssignmentExtensionStatus status;
    private Long decidedById;
    private String decidedByName;
    private LocalDateTime decidedAt;
    private LocalDateTime createdAt;
}

