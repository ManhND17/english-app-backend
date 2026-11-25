package com.example.english_app.service.classroom;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.service.tutor.port.CourseAccessPort;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TutorCourseAccessAdapter implements CourseAccessPort {

    private final CourseStudentRepository courseStudents;
    private final JdbcTemplate jdbc;

    @Override
    public Set<Long> readableCourseIds(long userId, Role role) {
        return switch (role) {
            case ADMIN -> null;
            case TEACHER -> new HashSet<>(jdbc.queryForList("SELECT id FROM classes WHERE teacher_id = ?", Long.class,
                    userId));
            case STUDENT -> new HashSet<>(courseStudents.findActiveCourseIdsByStudentId(userId));
        };
    }
}
