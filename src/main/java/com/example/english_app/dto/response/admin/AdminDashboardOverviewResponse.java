package com.example.english_app.dto.response.admin;

import com.example.english_app.dto.response.UserStatsResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionSummaryResponse;
import com.example.english_app.entity.enums.AdminAlertCode;
import com.example.english_app.entity.enums.AlertSeverity;
import com.example.english_app.entity.enums.CourseStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Current state of the whole system for the admin dashboard, counted over every row.
 *
 * @param alerts most severe first
 */
public record AdminDashboardOverviewResponse(
        LocalDateTime generatedAt,
        UserStatsResponse users,
        Learners learners,
        Courses courses,
        AdminSubscriptionSummaryResponse subscriptions,
        Content content,
        EnrollmentRequests enrollmentRequests,
        List<Alert> alerts) {

    /** Learners with at least one study session today, in the last 7 days and in the last 30 days. */
    public record Learners(long today, long last7Days, long last30Days) {
    }

    /**
     * @param active         courses switched on, whatever their status
     * @param open           active courses that have not ENDED
     * @param activeByStatus active courses per status (every status present, 0 if none)
     */
    public record Courses(long total, long active, long open, Map<CourseStatus, Long> activeByStatus,
                          List<TeacherWorkload> teacherWorkloads) {
    }

    /** @param activeStudents learners enrolled (ACTIVE) in the teacher's open courses */
    public record TeacherWorkload(long teacherId, String fullName, long openCourses, long totalCourses,
                                  long activeStudents) {
    }

    /**
     * @param topicsWithoutWords active topics with no PUBLISHED word, so learners see them empty
     * @param speakingTotal      system scenarios only; learners' own scenarios are left out
     */
    public record Content(long vocabularyTotal, long vocabularyPublished, long topicsActive, long topicsWithoutWords,
                          long exercisesDraft, long exercisesPublished, long speakingTotal, long speakingActive,
                          long ipaPhonemes, long announcements, PlacementMatrix placementMatrix) {
    }

    /**
     * Placement question bank as a CEFR × skill matrix.
     *
     * @param sparseCells cells with at least one but fewer than {@code sparseThreshold} active questions
     */
    public record PlacementMatrix(int cells, int emptyCells, int sparseCells, int sparseThreshold,
                                  long activeQuestions) {
    }

    /** @param overdue pending for longer than {@code overdueHours} */
    public record EnrollmentRequests(long pending, long overdue, int overdueHours) {
    }

    /**
     * @param message Vietnamese text ready to show
     * @param samples names of a few affected items, newest first; empty when the alert is not about named items
     */
    public record Alert(AdminAlertCode code, AlertSeverity severity, long count, String message,
                        List<String> samples) {
    }
}
