package com.example.english_app.controller;

import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.service.practice.SkillExerciseAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminSkillExerciseControllerTest {

    private final SkillExerciseAdminService adminService = mock(SkillExerciseAdminService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AdminSkillExerciseController(adminService)).build();
    }

    @Test
    void returnsAggregateDetailIncludingPublishReadiness() throws Exception {
        when(adminService.get(12L)).thenReturn(response());

        mvc.perform(get("/api/v1/admin/skill-exercises/12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(12))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.publishValidation.valid").value(true));

        verify(adminService).get(12L);
    }

    @Test
    void allEndpointsAreRestrictedToAdmin() {
        PreAuthorize security = AdminSkillExerciseController.class.getAnnotation(PreAuthorize.class);

        assertThat(security).isNotNull();
        assertThat(security.value()).isEqualTo("hasRole('ADMIN')");
    }

    private AdminSkillExerciseResponse response() {
        return new AdminSkillExerciseResponse(
                12L,
                PracticeSkill.READING,
                CefrLevel.A1,
                (short) 2,
                "Đời sống",
                null,
                null,
                null,
                "A day at school",
                "A short passage",
                null,
                null,
                null,
                (short) 5,
                ExerciseStatus.DRAFT,
                (short) 1,
                null,
                ExerciseOrigin.MANUAL,
                null,
                null,
                null,
                null,
                null,
                0L,
                List.of(),
                new ExerciseContentValidationResponse(true, List.of(), List.of()));
    }
}
