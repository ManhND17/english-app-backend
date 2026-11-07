package com.example.english_app.controller.classroom;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Only admins run a course (enrollment, roadmap, materials); its teacher reads them and teaches. */
class TeacherCourseAuthorizationContractTest {

    @Test
    void enrollingStudentsIsRestrictedToAdmins() {
        assertThat(preAuthorize("findStudentCandidates")).isEqualTo("hasRole('ADMIN')");
        assertThat(preAuthorize("addStudentToCourse")).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void changingOrRemovingAnEnrollmentIsRestrictedToAdmins() {
        assertThat(preAuthorize("updateStudentStatus")).isEqualTo("hasRole('ADMIN')");
        assertThat(preAuthorize("removeStudentFromCourse")).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void teachersStillReadTheirCourses() {
        assertThat(TeacherCourseController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAnyRole('TEACHER', 'ADMIN')");
        assertThat(preAuthorize("getStudentsInCourse")).isNull();
    }

    @Test
    void roadmapAndMaterialsAreWrittenByAdminsOnly() {
        for (String write : List.of("createSyllabusItem", "updateSyllabusItem", "deleteSyllabusItem")) {
            assertThat(preAuthorize(SyllabusController.class, write)).as(write).isEqualTo("hasRole('ADMIN')");
        }
        for (Method method : TeachingMaterialController.class.getDeclaredMethods()) {
            boolean write = method.isAnnotationPresent(PostMapping.class) || method.isAnnotationPresent(PutMapping.class)
                    || method.isAnnotationPresent(DeleteMapping.class);
            if (write) {
                assertThat(method.getAnnotation(PreAuthorize.class).value()).as(method.getName()).isEqualTo("hasRole('ADMIN')");
            }
        }
    }

    private static String preAuthorize(String methodName) {
        return preAuthorize(TeacherCourseController.class, methodName);
    }

    private static String preAuthorize(Class<?> controller, String methodName) {
        Method method = Arrays.stream(controller.getDeclaredMethods())
                .filter(m -> m.getName().equals(methodName))
                .findFirst()
                .orElseThrow();
        PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
        return annotation == null ? null : annotation.value();
    }
}
