package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.AssignmentSubmissionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** Teacher view of a vocabulary assignment: how far each student of the course is, submitted or not. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VocabularyAssignmentProgressResponse {
    private Long assignmentId;
    /** Words of the assignment now (fixed when given, minus hidden ones). */
    private Integer total;
    /** Not submitted first, then by progress. */
    private List<Student> students;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Student {
        private Long studentId;
        private String fullName;
        private Integer done;
        private Integer replayNeeded;
        /** Null until the student submits. */
        private AssignmentSubmissionStatus submissionStatus;
        /** Latest round the student completed in the topic; null if none. */
        private LocalDateTime lastPlayedAt;
    }
}
