package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class AssignmentSubmissionResponse {
    private Long id;
    private Long assignmentId;
    private Long studentId;
    private SubmissionStudentResponse studentInfo;
    private Long resultRefId;
    private BigDecimal autoScore;
    private BigDecimal score;
    private Long scoreOverriddenById;
    private String scoreOverriddenByName;
    private LocalDateTime scoreOverriddenAt;
    private Boolean late;
    private Long gradingRevision;
    private AssignmentSubmissionStatus status;
    private LocalDateTime submittedAt;
    private String teacherCommentText;
    private String teacherAudioCommentUrl;
    private LocalDateTime commentedAt;
    private LocalDateTime gradedAt;
    private LocalDateTime updatedAt;
}
