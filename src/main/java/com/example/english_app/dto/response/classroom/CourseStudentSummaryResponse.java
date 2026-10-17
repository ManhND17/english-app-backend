package com.example.english_app.dto.response.classroom;

import lombok.Builder;
import lombok.Data;

/** Counters of a course's students, whatever the list's search and status filter. */
@Data
@Builder
public class CourseStudentSummaryResponse {
    private long total;
    private long active;
    private long inactive;
    /** Mean of the students' average graded scores; null while nothing is graded. */
    private Double averageScore;
    /** Students with at least one graded assignment. */
    private long gradedStudents;
}
