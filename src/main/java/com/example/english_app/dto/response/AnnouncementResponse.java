package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.notification.Announcement;

import java.time.LocalDateTime;

public record AnnouncementResponse(
        Long id,
        Announcement.Kind kind,
        Announcement.Audience audience,
        Long courseId,
        String courseName,
        Long assignmentId,
        String assignmentTitle,
        String title,
        String body,
        int recipientCount,
        Long senderId,
        String senderName,
        LocalDateTime createdAt) {

    /**
     * {@code remindedCount} students were notified; {@code skippedCount} had already been reminded of this assignment
     * in the current hour and were left alone. {@code announcement} is null when nobody was notified.
     */
    public record ReminderResult(int remindedCount, int skippedCount, AnnouncementResponse announcement) {
    }

    /** A student of the course who has not submitted the assignment yet. */
    public record PendingStudent(Long studentId, String fullName, String email, String avatarUrl) {
    }

    /** An assignment of a course, for picking what to remind: how many ACTIVE students have not submitted it. */
    public record ReminderAssignment(Long id, String title, ModuleType moduleType, LocalDateTime deadlineAt,
                                     int pendingCount) {
    }
}
