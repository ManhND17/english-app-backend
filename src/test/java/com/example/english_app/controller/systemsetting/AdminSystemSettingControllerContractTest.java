package com.example.english_app.controller.systemsetting;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** Game formulas change what every learner earns, so only admins may read or write them; teachers are excluded on purpose. */
class AdminSystemSettingControllerContractTest {

    @Test
    void theWholeControllerIsRestrictedToAdmins() {
        assertThat(AdminSystemSettingController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void noEndpointWidensTheCourseLevelRestriction() {
        for (Method method : AdminSystemSettingController.class.getDeclaredMethods()) {
            PreAuthorize override = method.getAnnotation(PreAuthorize.class);
            if (override != null) {
                assertThat(override.value()).as(method.getName()).isEqualTo("hasRole('ADMIN')");
            }
        }
    }

    @Test
    void servesTheDocumentedPaths() {
        assertThat(AdminSystemSettingController.class.getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/v1/admin/settings");
        assertThat(mapping(GetMapping.class, "list")).isEmpty();
        assertThat(mapping(GetMapping.class, "history")).containsExactly("/history");
        assertThat(mapping(GetMapping.class, "algorithms")).containsExactly("/algorithms");
        assertThat(mapping(PutMapping.class, "update")).containsExactly("/{group}");
        assertThat(mapping(DeleteMapping.class, "reset")).containsExactly("/{group}");
    }

    @Test
    void algorithmParametersAreReadOnly() {
        long writes = Arrays.stream(AdminSystemSettingController.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("algorithms"))
                .filter(m -> m.isAnnotationPresent(PutMapping.class) || m.isAnnotationPresent(DeleteMapping.class)
                        || m.isAnnotationPresent(org.springframework.web.bind.annotation.PostMapping.class)
                        || m.isAnnotationPresent(org.springframework.web.bind.annotation.PatchMapping.class))
                .count();

        assertThat(writes).isZero();
        // The group names editable through PUT/DELETE must not include anything the algorithms page shows.
        assertThat(java.util.Arrays.stream(com.example.english_app.service.systemsetting.SettingGroup.values()).map(Enum::name))
                .noneMatch(name -> name.contains("SM2") || name.contains("CAT") || name.contains("ADAPTIVE")
                        || name.contains("LEARNER") || name.contains("RECOMMENDATION"));
    }

    private static String[] mapping(Class<? extends java.lang.annotation.Annotation> type, String methodName) {
        Method method = Arrays.stream(AdminSystemSettingController.class.getDeclaredMethods())
                .filter(m -> m.getName().equals(methodName)).findFirst().orElseThrow();
        var annotation = method.getAnnotation(type);
        if (annotation instanceof GetMapping get) {
            return get.value();
        }
        if (annotation instanceof PutMapping put) {
            return put.value();
        }
        return ((DeleteMapping) annotation).value();
    }
}
