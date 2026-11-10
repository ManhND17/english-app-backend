package com.example.english_app.entity.enums;

/** What the mobile app should offer a student on a course card; decided by the backend, never inferred by the client. */
public enum CourseCtaAction {
    /** Show the enroll button: {@code POST /student/courses/{courseId}/enrollment-requests}. */
    REQUEST_ENROLLMENT,
    /** The student already has a PENDING or WAITLISTED request: open it (it can be cancelled). */
    VIEW_REQUEST,
    /** The student's plan does not cover the course: send them to the subscription plans screen. */
    UPGRADE_PLAN,
    /** Enrollment is not possible right now (full, not open yet, closed, too many pending requests): disabled button. */
    NOT_AVAILABLE
}
