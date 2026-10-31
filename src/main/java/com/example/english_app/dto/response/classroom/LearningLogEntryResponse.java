package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.LearnerSkill;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * One line of a teacher's learning log: what a student of their classes did (a study activity, a graded or
 * submitted assignment, a milestone reached), on what, with which score and for how long; the course is one of the
 * teacher's courses the student is in.
 *
 * @param type     a LearningEventType name, ASSIGNMENT_SUBMITTED or MILESTONE
 * @param subtype  the milestone type (STREAK, ACTIVITY_COUNT, SKILL_MASTERY, ROADMAP_MODULE, ROADMAP_WEEK, ROADMAP)
 * @param payload  the milestone's stored values (streak, threshold, skill, weekNumber…), to word it
 */
public record LearningLogEntryResponse(
        LocalDateTime occurredAt,
        String type,
        LearnerSkill skill,
        String title,
        Short score,
        Integer durationSeconds,
        Long studentId,
        String studentName,
        String avatarUrl,
        Long courseId,
        String courseName,
        String subtype,
        Map<String, Object> payload) {
}
