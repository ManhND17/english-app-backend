package com.example.english_app.controller.vocabulary;

import com.example.english_app.controller.content.ContentSourceController;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** Publishing to every student and bulk imports are admin decisions; teachers only prepare words for review. */
class VocabularyReviewAuthorizationContractTest {

    @Test
    void approvingRejectingAndBulkReviewAreRestrictedToAdmins() {
        for (String name : new String[] {"approve", "reject", "bulkReview"}) {
            assertThat(methodAuthorization(AdminVocabularyController.class, name))
                    .as(name)
                    .isEqualTo("hasRole('ADMIN')");
        }
    }

    @Test
    void vocabularyImportIsRestrictedToAdmins() {
        PreAuthorize annotation = AdminVocabularyImportController.class.getAnnotation(PreAuthorize.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasRole('ADMIN')");
        assertThat(Arrays.stream(AdminVocabularyImportController.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(PreAuthorize.class)))
                .as("no endpoint widens the class rule")
                .isEmpty();
    }

    @Test
    void contentSourcesNeedOnlyASignedInUser() {
        PreAuthorize annotation = ContentSourceController.class.getAnnotation(PreAuthorize.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("isAuthenticated()");
    }

    private static String methodAuthorization(Class<?> controller, String name) {
        Method method = Arrays.stream(controller.getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(name))
                .findFirst()
                .orElseThrow();
        PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
        assertThat(annotation).as(name).isNotNull();
        return annotation.value();
    }
}
