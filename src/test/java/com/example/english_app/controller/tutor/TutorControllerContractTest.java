package com.example.english_app.controller.tutor;

import com.example.english_app.annotation.RateLimitedAi;
import com.example.english_app.controller.admin.AdminTutorController;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** Every role and plan may use the tutor (spec D1–D3); only admins see usage and trigger reindexing. */
class TutorControllerContractTest {

    @Test
    void everyRoleMayUseTheTutor() {
        assertThat(TutorController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAnyRole('STUDENT', 'TEACHER', 'ADMIN')");
        for (Method method : TutorController.class.getDeclaredMethods()) {
            assertThat(method.getAnnotation(PreAuthorize.class)).as(method.getName()).isNull();
        }
    }

    @Test
    void noPlanQuotaIsAppliedToTheTutor() {
        assertThat(Arrays.stream(TutorController.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(RateLimitedAi.class))).isEmpty();
    }

    @Test
    void usageAndReindexingAreForAdminsOnly() {
        assertThat(AdminTutorController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('ADMIN')");
    }
}
