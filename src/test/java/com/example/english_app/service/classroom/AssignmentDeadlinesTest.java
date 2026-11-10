package com.example.english_app.service.classroom;

import com.example.english_app.entity.classroom.Assignment;
import com.example.english_app.entity.classroom.AssignmentExtension;
import com.example.english_app.entity.enums.AssignmentExtensionStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class AssignmentDeadlinesTest {

    // 2026-11-09 is a Monday.
    private static LocalDateTime at(int day, int hour) {
        return LocalDate.of(2026, 11, day).atTime(hour, 0);
    }

    private static AssignmentExtension extension(AssignmentExtensionStatus status, LocalDateTime deadline) {
        return AssignmentExtension.builder().status(status).requestedDeadline(deadline).build();
    }

    @Test
    void onlyAnApprovedExtensionReplacesTheAssignmentDeadline() {
        Assignment assignment = Assignment.builder().deadlineAt(at(15, 23)).build();

        assertThat(AssignmentDeadlines.effective(assignment, null)).isEqualTo(at(15, 23));
        assertThat(AssignmentDeadlines.effective(assignment, extension(AssignmentExtensionStatus.REQUESTED, at(20, 23))))
                .isEqualTo(at(15, 23));
        assertThat(AssignmentDeadlines.effective(assignment, extension(AssignmentExtensionStatus.REJECTED, at(20, 23))))
                .isEqualTo(at(15, 23));
        assertThat(AssignmentDeadlines.effective(assignment, extension(AssignmentExtensionStatus.APPROVED, at(20, 23))))
                .isEqualTo(at(20, 23));
        assertThat(AssignmentDeadlines.effective(assignment, extension(AssignmentExtensionStatus.APPROVED, null)))
                .isEqualTo(at(15, 23));
    }

    @Test
    void activityDeadlineIsCustomThenFridayToSundayNextSundayThenThisSunday() {
        LocalDate monday = LocalDate.of(2026, 11, 9);

        assertThat(AssignmentDeadlines.forActivity(monday, 2, null)).isEqualTo(LocalDate.of(2026, 11, 15).atTime(23, 59, 59));
        assertThat(AssignmentDeadlines.forActivity(monday, 4, null)).isEqualTo(LocalDate.of(2026, 11, 15).atTime(23, 59, 59));
        assertThat(AssignmentDeadlines.forActivity(monday, 5, null)).isEqualTo(LocalDate.of(2026, 11, 22).atTime(23, 59, 59));
        assertThat(AssignmentDeadlines.forActivity(monday, 7, null)).isEqualTo(LocalDate.of(2026, 11, 22).atTime(23, 59, 59));
        assertThat(AssignmentDeadlines.forActivity(monday, 6, at(30, 8))).isEqualTo(at(30, 8));
    }

    @Test
    void pastTheEffectiveDeadlineIsAlwaysLate() {
        assertThat(AssignmentDeadlines.isLate(at(16, 0), at(15, 23), at(9, 0), at(2, 0))).isTrue();
        assertThat(AssignmentDeadlines.isLate(at(16, 0), at(15, 23), null, null)).isTrue();
        assertThat(AssignmentDeadlines.isLate(at(15, 22), at(15, 23), null, null)).isFalse();
    }

    @Test
    void withoutOpeningDayOrDeadlineNothingIsLate() {
        assertThat(AssignmentDeadlines.isLate(at(30, 0), null, null, at(2, 0))).isFalse();
    }

    @Test
    void regularStudentIsLateFromTheDayAfterTheAssignmentOpens() {
        LocalDateTime joinedMonday = at(2, 8);
        assertThat(AssignmentDeadlines.isLate(at(9, 23), null, at(9, 0), joinedMonday)).isFalse();
        assertThat(AssignmentDeadlines.isLate(at(10, 1), null, at(9, 0), joinedMonday)).isTrue();
        assertThat(AssignmentDeadlines.isLate(at(10, 1), null, at(9, 0), null)).isTrue();
    }

    @Test
    void workOpenedBeforeTheStudentJoinedIsRevisionNeverLate() {
        LocalDateTime joinedWednesday = at(11, 8);
        assertThat(AssignmentDeadlines.isLate(at(20, 0), null, at(9, 0), joinedWednesday)).isFalse();
    }

    @Test
    void joiningFridayToSundayGivesSevenDaysOfGrace() {
        LocalDateTime nextMondayAssignment = at(16, 0);

        LocalDateTime joinedFriday = at(13, 8);
        assertThat(AssignmentDeadlines.isLate(at(20, 23), null, nextMondayAssignment, joinedFriday)).isFalse();
        assertThat(AssignmentDeadlines.isLate(at(21, 0), null, nextMondayAssignment, joinedFriday)).isTrue();

        LocalDateTime joinedSunday = at(15, 8);
        assertThat(AssignmentDeadlines.isLate(at(22, 23), null, nextMondayAssignment, joinedSunday)).isFalse();
        assertThat(AssignmentDeadlines.isLate(at(23, 0), null, nextMondayAssignment, joinedSunday)).isTrue();
    }

    @Test
    void joiningMidWeekGetsNoGrace() {
        LocalDateTime joinedWednesday = at(11, 8);
        assertThat(AssignmentDeadlines.isLate(at(17, 1), null, at(16, 0), joinedWednesday)).isTrue();
    }
}
