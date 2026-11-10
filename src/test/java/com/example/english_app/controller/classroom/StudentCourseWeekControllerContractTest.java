package com.example.english_app.controller.classroom;

import com.example.english_app.dto.response.classroom.CourseWeekActivityResponse;
import com.example.english_app.dto.response.classroom.CourseWeekDetailResponse;
import com.example.english_app.dto.response.classroom.CourseWeekResponse;
import com.example.english_app.entity.enums.CourseActivityType;
import com.example.english_app.entity.enums.CourseWeekStatus;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.GlobalExceptionHandler;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.classroom.CourseWeekService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentCourseWeekControllerContractTest {

    private final CourseWeekService weekService = mock(CourseWeekService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new StudentCourseWeekController(weekService, userRepository))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void isStudentOnlyWhileTheTeacherWeekControllerStaysTeacherAndAdminOnly() {
        assertThat(StudentCourseWeekController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('STUDENT')");
        assertThat(CourseWeekController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAnyRole('TEACHER', 'ADMIN')");
    }

    @Test
    void returnsWeeksWithAssignmentFlagDeadlineAndNoMeetingUrl() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("student@example.com", "pw"));
        when(userRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(User.builder().id(10L).email("student@example.com").build()));
        when(weekService.getPublishedWeekDetailsForStudent(15L, 10L)).thenReturn(List.of(
                CourseWeekDetailResponse.builder()
                        .week(CourseWeekResponse.builder().id(45L).classId(15L).weekNumber((short) 2)
                                .status(CourseWeekStatus.PUBLISHED).build())
                        .activities(List.of(CourseWeekActivityResponse.builder()
                                .id(121L).activityType(CourseActivityType.VOCABULARY).assignmentId(340L)
                                .hasAssignment(true).effectiveDeadlineAt(LocalDateTime.of(2026, 11, 16, 23, 59, 59))
                                .liveMeetingUrl(null).build()))
                        .build()));

        mvc.perform(get("/api/v1/student/courses/15/weeks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].week.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data[0].activities[0].hasAssignment").value(true))
                .andExpect(jsonPath("$.data[0].activities[0].assignmentId").value(340))
                .andExpect(jsonPath("$.data[0].activities[0].effectiveDeadlineAt").exists())
                .andExpect(jsonPath("$.data[0].activities[0].liveMeetingUrl").doesNotExist());
    }
}
