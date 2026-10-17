package com.example.english_app.dto.response.classroom;

import lombok.Builder;
import lombok.Data;

/** Counters of all the course's assignments, whatever the list's search; submissions of ACTIVE students only. */
@Data
@Builder
public class AssignmentSummaryResponse {
    private long total;
    /** Assignments without a deadline or whose deadline has not passed. */
    private long open;
    private long activeStudents;
    /** Submissions not graded yet (SUBMITTED + LATE). */
    private long pendingGrading;
    private long submitted;
    /** total × activeStudents: every active student submitting every assignment. */
    private long expected;
}
