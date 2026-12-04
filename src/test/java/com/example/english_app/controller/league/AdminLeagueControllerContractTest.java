package com.example.english_app.controller.league;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class AdminLeagueControllerContractTest {

    @Test
    void everyLeagueAdminEndpointIsRestrictedToAdmins() {
        PreAuthorize annotation = AdminLeagueController.class.getAnnotation(PreAuthorize.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void noLeagueAdminEndpointWeakensTheClassLevelRestriction() {
        for (var method : AdminLeagueController.class.getDeclaredMethods()) {
            assertThat(method.getAnnotation(PreAuthorize.class)).as(method.getName()).isNull();
        }
    }

    @Test
    void studentsKeepTheirOwnLeagueEndpointAndNothingElse() throws NoSuchMethodException {
        PreAuthorize annotation = LeagueController.class.getDeclaredMethod("myLeague").getAnnotation(PreAuthorize.class);

        assertThat(annotation.value()).isEqualTo("hasRole('STUDENT')");
    }
}
