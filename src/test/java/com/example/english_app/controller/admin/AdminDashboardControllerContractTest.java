package com.example.english_app.controller.admin;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class AdminDashboardControllerContractTest {

    @Test
    void dashboardIsRestrictedToAdmins() {
        PreAuthorize annotation = AdminDashboardController.class.getAnnotation(PreAuthorize.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void auditLogIsRestrictedToAdmins() {
        PreAuthorize annotation = AdminAuditLogController.class.getAnnotation(PreAuthorize.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void teachingScheduleIsRestrictedToAdmins() {
        PreAuthorize annotation = AdminTeachingScheduleController.class.getAnnotation(PreAuthorize.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasRole('ADMIN')");
    }
}
