package com.example.english_app.dto.response.admin;

import java.time.LocalDate;
import java.util.List;

/** Every active teacher's live-session load over seven days from {@code from}; cancelled sessions are not counted. */
public record AdminTeachingScheduleResponse(LocalDate from, LocalDate to, List<TeacherLoad> teachers) {

    /**
     * {@code runningCourses} counts courses enrolling or in progress; {@code clashes} counts pairs of the teacher's
     * sessions that overlap in time. {@code days} has one entry per day, Monday first.
     */
    public record TeacherLoad(Long teacherId, String fullName, String email, String avatarUrl, int runningCourses,
            int sessions, int minutes, int clashes, List<DayLoad> days) {
    }

    public record DayLoad(LocalDate date, int sessions, int minutes) {
    }
}
