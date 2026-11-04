package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.entity.enums.ModuleType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Responses of /api/v1/teacher/dashboard (TeacherDashboardController). */
public final class TeacherDashboardResponses {

    private TeacherDashboardResponses() {
    }

    /** One day of the teacher's classes: submissions and gradings, and the students' own study. */
    public record ActivityDay(LocalDate date, long submitted, long graded, long activeLearners, long studyMinutes) {
    }

    /** Average graded score of one kind of assignment, last 30 days against the 30 before; null when none. */
    public record SkillSummary(ModuleType moduleType, Integer averageScore, Integer previousAverage, long attempts) {
    }

    /** Why a student is flagged, worst first. */
    public enum AtRiskReason {
        /** Their plan no longer covers the course: they cannot open it. */
        NO_PLAN,
        /** No study for {@code value} days. */
        INACTIVE,
        /** {@code value} late or missed submissions in 30 days. */
        LATE_SUBMISSIONS,
        /** Average graded score {@code value} in 30 days. */
        LOW_SCORE
    }

    public record AtRiskStudent(Long studentId, String fullName, String avatarUrl, Long courseId, String courseName,
            AtRiskReason reason, Integer value) {
    }

    public enum ActivityType { SUBMITTED, GRADED, ENROLLED, MATERIAL_UPLOADED }

    /** One feed line; actorName is the student (null for an uploaded material), title the assignment or material. */
    public record RecentActivity(ActivityType type, String actorName, Long courseId, String courseName, String title,
            LocalDateTime occurredAt) {
    }

    /** A student's final assessment, with one of the teacher's courses they are in. */
    public record FinalResult(Long assessmentId, Long studentId, String fullName, String avatarUrl, Long courseId,
            String courseName, CefrLevel cefrBefore, CefrLevel cefrAfter, boolean skipped,
            CourseAssessmentStatus status, LocalDateTime completedAt) {
    }

    public record WordMistake(Long vocabularyId, String word, String definitionVi, long incorrect, long correct,
            long students) {
    }

    public record PhonemeWeakness(String symbol, int averageScore, long practiceCount) {
    }

    /** One score band, [from, to] inclusive. */
    public record ScoreBucket(int from, int to, long count) {
    }

    /**
     * Scores graded from {@code from} to {@code to} (inclusive days) in five bands (0-49, 50-64, 65-79, 80-89,
     * 90-100), with how many submissions and students they cover and their average and median; null averages when
     * nothing was graded.
     */
    public record ScoreDistribution(LocalDate from, LocalDate to, List<ScoreBucket> buckets, long submissions,
            long students, Integer average, Integer median) {
    }

    /** What the teacher's students get wrong most: words (all time) and sounds (last 30 days). */
    public record CommonMistakes(List<WordMistake> words, List<PhonemeWeakness> phonemes) {
    }

    /** One course the teacher runs: enrollments (all and active), its assignments with stats, ungraded submissions. */
    public record CourseSummary(CourseResponse course, long totalStudents, long activeStudents,
            List<AssignmentResponse> assignments, long pendingGrading) {
    }

    /**
     * Everything the teacher overview shows when it opens. Each section is read on its own: one that fails is empty
     * and named in {@code failedSections} (courses, activity, skills, atRisk, recentActivity), the others still come.
     */
    public record Overview(List<CourseSummary> courses, List<ActivityDay> activity, List<SkillSummary> skills,
            List<AtRiskStudent> atRisk, List<RecentActivity> recentActivity, List<String> failedSections) {
    }
}
