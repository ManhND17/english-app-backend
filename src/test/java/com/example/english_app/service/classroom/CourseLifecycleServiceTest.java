package com.example.english_app.service.classroom;

import com.example.english_app.repository.classroom.CourseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourseLifecycleServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private EnrollmentLifecycleService enrollmentLifecycleService;

    @InjectMocks
    private CourseLifecycleService service;

    @Test
    void advanceByDateTransitionsCoursesAndCancelsPendingForClosedCourses() {
        LocalDate today = LocalDate.of(2026, 11, 8);
        when(courseRepository.endFinishedCourses(today)).thenReturn(1);
        when(courseRepository.startCourses(today)).thenReturn(2);
        when(courseRepository.openEnrollment(today)).thenReturn(3);

        service.advanceByDate(today);

        InOrder order = inOrder(courseRepository, enrollmentLifecycleService);
        order.verify(courseRepository).endFinishedCourses(today);
        order.verify(courseRepository).startCourses(today);
        order.verify(courseRepository).openEnrollment(today);
        order.verify(enrollmentLifecycleService).cancelPendingForClosedCourses(today);
    }
}

