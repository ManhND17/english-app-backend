package com.example.english_app.service.classroom;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClassPlanExpiryServiceTest {

    private final CourseStudentRepository courseStudents = mock(CourseStudentRepository.class);
    private final com.example.english_app.service.notification.NotificationOutboxService notifications = mock(com.example.english_app.service.notification.NotificationOutboxService.class);
    private final ClassPlanExpiryService service = new ClassPlanExpiryService(courseStudents, notifications);

    @Test
    void removesStudentsOfEachPaidTierWhosePlanLapsedPastTheGrace() {
        ReflectionTestUtils.setField(service, "grace", Duration.ofHours(24));
        LocalDateTime graceStart = LocalDateTime.now().minusHours(24);
        when(courseStudents.deactivateWithoutPlan(eq(PlanName.PREMIUM), any(), any(), any())).thenReturn(2);
        when(courseStudents.deactivateWithoutPlan(eq(PlanName.PRO_MAX), any(), any(), any())).thenReturn(1);

        assertEquals(3, service.removeStudentsWithoutPlan());

        verify(courseStudents).deactivateWithoutPlan(eq(PlanName.PREMIUM),
                eq(List.of(PlanName.PREMIUM, PlanName.PRO_MAX)), argThat(since -> !since.isBefore(graceStart)), any());
        verify(courseStudents).deactivateWithoutPlan(eq(PlanName.PRO_MAX), eq(List.of(PlanName.PRO_MAX)), any(), any());
        verify(courseStudents, never()).deactivateWithoutPlan(eq(PlanName.BASIC), any(), any(), any());
    }

    @Test
    void tellsEachRemovedStudentWhy() {
        ReflectionTestUtils.setField(service, "grace", Duration.ofHours(24));
        com.example.english_app.entity.classroom.CourseStudent leaving =
                com.example.english_app.entity.classroom.CourseStudent.builder().id(30L)
                        .student(com.example.english_app.entity.user.User.builder().id(7L).build())
                        .course(com.example.english_app.entity.classroom.Course.builder().id(10L).name("IELTS 6.5").build())
                        .build();
        when(courseStudents.findActiveWithoutPlan(eq(PlanName.PREMIUM), any(), any())).thenReturn(List.of(leaving));
        when(courseStudents.deactivateWithoutPlan(eq(PlanName.PREMIUM), any(), any(), any())).thenReturn(1);

        service.removeStudentsWithoutPlan();

        verify(notifications).enqueue(eq(7L), any(), eq("Tạm rời khóa học IELTS 6.5"), any(),
                argThat(key -> key.startsWith("class-plan-expired:30:")), any());
    }
}
