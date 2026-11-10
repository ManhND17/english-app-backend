package com.example.english_app.service.classroom;

import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentExtension;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Single rule for the deadline a student is held to, shared by the lists, the roadmap and submit so they cannot drift. */
public final class AssignmentDeadlines {

    private AssignmentDeadlines() {
    }

    /** Only an APPROVED extension counts; {@code extension} may be null. */
    public static LocalDateTime effective(Assignment assignment, AssignmentExtension extension) {
        if (extension != null && extension.getStatus() == AssignmentExtensionStatus.APPROVED
                && extension.getRequestedDeadline() != null) {
            return extension.getRequestedDeadline();
        }
        return assignment.getDeadlineAt();
    }

    /** A custom deadline wins; Friday to Sunday activities are due the Sunday after next week's start, others this Sunday. */
    public static LocalDateTime forActivity(LocalDate weekStart, int dayOfWeek, LocalDateTime customDeadline) {
        if (customDeadline != null) {
            return customDeadline;
        }
        int daysToSunday = dayOfWeek >= 5 ? 13 : 6;
        return weekStart.plusDays(daysToSunday).atTime(23, 59, 59);
    }

    /**
     * Past the deadline is always late. Otherwise the assignment is due on the day it opens, except for a student who
     * joined later: work opened before they joined is revision, and someone joining Friday to Sunday gets 7 days.
     */
    public static boolean isLate(LocalDateTime submittedAt, LocalDateTime effectiveDeadline,
                                 LocalDateTime availableFrom, LocalDateTime joinedAt) {
        if (effectiveDeadline != null && submittedAt.isAfter(effectiveDeadline)) {
            return true;
        }
        if (availableFrom == null) {
            return false;
        }
        LocalDate activityDate = availableFrom.toLocalDate();
        LocalDate submittedDate = submittedAt.toLocalDate();
        if (joinedAt == null) {
            return submittedDate.isAfter(activityDate);
        }
        LocalDate joinedDate = joinedAt.toLocalDate();
        boolean joinedFridayToSunday = joinedDate.getDayOfWeek().getValue() >= 5;
        if (activityDate.isBefore(joinedDate) || (joinedFridayToSunday && !submittedDate.isAfter(joinedDate.plusDays(7)))) {
            return false;
        }
        return submittedDate.isAfter(activityDate);
    }
}
