package com.example.english_app.dto.request;

import com.example.english_app.entity.notification.Announcement;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * {@code courseId} is required for the COURSE audience and {@code userIds} for SELECTED_USERS; each is ignored for
 * the other audiences.
 */
public record AnnouncementRequest(
        @NotNull(message = "audience is required") Announcement.Audience audience,
        Long courseId,
        @NotBlank(message = "title is required") @Size(max = 150) String title,
        @NotBlank(message = "body is required") @Size(max = 2000) String body,
        @Size(max = 500) List<Long> userIds) {

    /**
     * Reminds the students who have not submitted the assignment. {@code studentIds} empty = all of them; otherwise
     * only those of the listed students who still have not submitted. {@code message} is an optional note.
     */
    public record Reminder(
            @NotNull(message = "assignmentId is required") Long assignmentId,
            @Size(max = 500) List<Long> studentIds,
            @Size(max = 500) String message) {
    }
}
