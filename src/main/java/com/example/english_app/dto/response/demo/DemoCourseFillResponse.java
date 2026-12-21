package com.example.english_app.dto.response.demo;

/** Counts of rows this run added; courses is how many real courses were looked at. */
public record DemoCourseFillResponse(
        int courses,
        int weeksAdded,
        int assignmentsAdded,
        int enrollments,
        int enrollmentRequests,
        int submissions,
        int extensions,
        int liveAttendances,
        int reviews,
        long durationMs) {
}
