package com.example.english_app.controller.practice;

import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.dto.response.practice.SkillExerciseGenerationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseOrigin;
import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.service.practice.SkillExerciseAdminService;
import com.example.english_app.service.practice.SkillExerciseGenerationService;
import com.example.english_app.service.practice.ListeningAudioService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminSkillExerciseControllerTest {

    private final SkillExerciseAdminService adminService = mock(SkillExerciseAdminService.class);
    private final SkillExerciseGenerationService generationService = mock(SkillExerciseGenerationService.class);
    private final ListeningAudioService listeningAudioService = mock(ListeningAudioService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                new AdminSkillExerciseController(adminService, generationService, listeningAudioService)).build();
    }

    @Test
    void returnsAggregateDetailIncludingPublishReadiness() throws Exception {
        when(adminService.get(12L)).thenReturn(response());

        mvc.perform(get("/api/v1/admin/skill-exercises/12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(12))
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.sourceCode").value("PROJECT_AUTHORED"))
                .andExpect(jsonPath("$.data.publishValidation.valid").value(true));

        verify(adminService).get(12L);
    }

    @Test
    void teachersAuthorDraftsButOnlyAdminPublishesOrArchives() throws Exception {
        PreAuthorize security = AdminSkillExerciseController.class.getAnnotation(PreAuthorize.class);

        assertThat(security).isNotNull();
        assertThat(security.value()).isEqualTo("hasAnyRole('ADMIN', 'TEACHER')");
        for (String method : List.of("publish", "archive")) {
            PreAuthorize adminOnly = AdminSkillExerciseController.class
                    .getMethod(method, Long.class)
                    .getAnnotation(PreAuthorize.class);
            assertThat(adminOnly).isNotNull();
            assertThat(adminOnly.value()).isEqualTo("hasRole('ADMIN')");
        }
    }

    @Test
    void generatesAiDraftBatch() throws Exception {
        when(generationService.generate(any())).thenReturn(
                new SkillExerciseGenerationResponse(1, 1, 0, List.of(response()), List.of(), List.of()));

        mvc.perform(post("/api/v1/admin/skill-exercises/generate")
                        .contentType("application/json")
                        .content("""
                                {"skill":"READING","cefr":"A1","topicId":2,"count":1}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.data.requestedCount").value(1))
                .andExpect(jsonPath("$.data.generatedCount").value(1))
                .andExpect(jsonPath("$.data.failedCount").value(0));

        verify(generationService).generate(any());
    }

    @Test
    void regeneratesListeningAudioForDraft() throws Exception {
        when(listeningAudioService.generate(12L)).thenReturn(response());

        mvc.perform(post("/api/v1/admin/skill-exercises/12/audio"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(12));

        verify(listeningAudioService).generate(12L);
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
