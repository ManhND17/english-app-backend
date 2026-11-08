package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.repository.classroom.CourseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Course status by date (weekly_course_design section 3): DRAFT → ENROLLING on {@code enrollmentOpenAt},
 * → IN_PROGRESS on {@code startDate}, → ENDED after {@code endDate}. Statuses only move forward.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CourseLifecycleService {

    private final CourseRepository courseRepository;
    private final EnrollmentLifecycleService enrollmentLifecycleService;

    @Transactional
    public void advanceByDate() {
        advanceByDate(LocalDate.now(AppTimeZone.ZONE));
    }

    @Transactional
    public void advanceByDate(LocalDate today) {
        int ended = courseRepository.endFinishedCourses(today);
        int started = courseRepository.startCourses(today);
        int enrolling = courseRepository.openEnrollment(today);
        if (ended + started + enrolling > 0) {
            log.info("Course status by date: {} ended, {} started, {} opened for enrollment", ended, started, enrolling);
        }
        enrollmentLifecycleService.cancelPendingForClosedCourses(today);
    }
}
