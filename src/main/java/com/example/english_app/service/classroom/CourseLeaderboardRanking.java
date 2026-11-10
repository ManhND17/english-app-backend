package com.example.english_app.service.classroom;

import com.example.english_app.dto.response.classroom.CourseLeaderboardEntryResponse;
import com.example.english_app.entity.enums.CourseLeaderboardMetric;

import java.util.Comparator;
import java.util.Objects;

/** Ordering, tie and "has a score" rules for each course leaderboard metric. */
final class CourseLeaderboardRanking {

    private CourseLeaderboardRanking() {
    }

    static Comparator<CourseLeaderboardEntryResponse> comparator(CourseLeaderboardMetric metric) {
        return switch (metric) {
            case COURSE_POINTS -> Comparator
                    .comparingInt(CourseLeaderboardEntryResponse::getSubmittedCount).reversed()
                    .thenComparing(Comparator.comparingDouble(CourseLeaderboardEntryResponse::getAverageScore).reversed())
                    .thenComparing(Comparator.comparingLong(CourseLeaderboardEntryResponse::getStudyMinutes).reversed())
                    .thenComparing(CourseLeaderboardEntryResponse::getLastSubmittedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case XP -> Comparator
                    .comparingLong(CourseLeaderboardEntryResponse::getXpEarned).reversed()
                    .thenComparing(Comparator.comparingLong(CourseLeaderboardEntryResponse::getStudyMinutes).reversed())
                    .thenComparing(CourseLeaderboardEntryResponse::getStudentId);
            case STUDY_TIME -> Comparator
                    .comparingLong(CourseLeaderboardEntryResponse::getStudyMinutes).reversed()
                    .thenComparing(Comparator.comparingLong(CourseLeaderboardEntryResponse::getXpEarned).reversed())
                    .thenComparing(CourseLeaderboardEntryResponse::getStudentId);
        };
    }

    /** Students with the same primary figure share a rank; secondary figures only order them for display. */
    static boolean sameStanding(CourseLeaderboardMetric metric, CourseLeaderboardEntryResponse a,
                                CourseLeaderboardEntryResponse b) {
        return switch (metric) {
            case COURSE_POINTS -> a.getSubmittedCount() == b.getSubmittedCount()
                    && Double.compare(a.getAverageScore(), b.getAverageScore()) == 0
                    && a.getStudyMinutes() == b.getStudyMinutes()
                    && Objects.equals(a.getLastSubmittedAt(), b.getLastSubmittedAt());
            case XP -> a.getXpEarned() == b.getXpEarned();
            case STUDY_TIME -> a.getStudyMinutes() == b.getStudyMinutes();
        };
    }

    static boolean hasScore(CourseLeaderboardMetric metric, CourseLeaderboardEntryResponse entry) {
        return switch (metric) {
            case COURSE_POINTS -> entry.getSubmittedCount() > 0;
            case XP -> entry.getXpEarned() > 0;
            case STUDY_TIME -> entry.getStudyMinutes() > 0;
        };
    }
}
