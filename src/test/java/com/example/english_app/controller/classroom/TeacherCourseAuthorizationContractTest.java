package com.example.english_app.controller.classroom;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** Only admins enroll students; teachers keep managing the students already in their courses. */
class TeacherCourseAuthorizationContractTest {

    @Test
    void enrollingStudentsIsRestrictedToAdmins() {
        assertThat(preAuthorize("findStudentCandidates")).isEqualTo("hasRole('ADMIN')");
        assertThat(preAuthorize("addStudentToCourse")).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void teachersStillManageTheirCourses() {
        assertThat(TeacherCourseController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAnyRole('TEACHER', 'ADMIN')");
        assertThat(preAuthorize("getStudentsInCourse")).isNull();
        assertThat(preAuthorize("updateStudentStatus")).isNull();
        assertThat(preAuthorize("removeStudentFromCourse")).isNull();
    }

    private static String preAuthorize(String methodName) {
        Method method = Arrays.stream(TeacherCourseController.class.getDeclaredMethods())
                .filter(m -> m.getName().equals(methodName))
                .findFirst()
                .orElseThrow();
        PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
        return annotation == null ? null : annotation.value();
    }
}
