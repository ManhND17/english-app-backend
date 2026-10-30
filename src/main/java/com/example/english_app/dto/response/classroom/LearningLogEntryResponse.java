package com.example.english_app.dto.response.classroom;

import com.example.english_app.entity.enums.LearnerSkill;

import java.time.LocalDateTime;

/**
 * One line of a teacher's learning log: what a student of their classes did, on what, with which score and for how
 * long; the course is one of the teacher's courses the student is in.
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
        String courseName) {
}
