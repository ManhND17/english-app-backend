package com.example.english_app.dto.response.classroom;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.Data;

/** Submission counters of one assignment, counted only for students currently ACTIVE in the course. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssignmentSubmissionStatsResponse {
    private Long activeStudents;
    /** All submissions (SUBMITTED + LATE + GRADED). */
    private Long submittedCount;
    /** Submissions that came in after the deadline, graded or not (status LATE only marks the ungraded ones). */
    private Long lateCount;
    private Long gradedCount;
    private Long notSubmittedCount;
}
