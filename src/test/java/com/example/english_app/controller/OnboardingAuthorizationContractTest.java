package com.example.english_app.controller;

import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class OnboardingAuthorizationContractTest {

    @Test
    void studentOnboardingEndpointsRequireStudentRole() {
        PreAuthorize authorization = AnnotatedElementUtils.findMergedAnnotation(
                OnboardingController.class, PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo("hasRole('STUDENT')");
    }

    @Test
    void administrativeOnboardingEndpointsRequireAdminRole() {
        PreAuthorize authorization = AnnotatedElementUtils.findMergedAnnotation(
                AdminOnboardingController.class, PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo("hasRole('ADMIN')");
    }
}
