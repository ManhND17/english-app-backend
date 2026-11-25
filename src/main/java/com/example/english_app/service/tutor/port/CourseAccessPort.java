package com.example.english_app.service.tutor.port;

import com.example.english_app.entity.enums.Role;
import java.util.Set;

/** Which courses' materials a user may ask the tutor about. Computed again on every question. */
public interface CourseAccessPort {

    /**
     * Students: courses with an ACTIVE enrollment; teachers: courses they teach; administrators: {@code null}, meaning
     * every course.
     */
    Set<Long> readableCourseIds(long userId, Role role);

    default boolean canRead(long userId, Role role, long courseId) {
        Set<Long> courses = readableCourseIds(userId, role);
        return courses == null || courses.contains(courseId);
    }
}
