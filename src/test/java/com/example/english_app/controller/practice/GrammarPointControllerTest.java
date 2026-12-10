package com.example.english_app.controller.practice;

import com.example.english_app.dto.response.practice.GrammarPointReferenceResponse;
import com.example.english_app.dto.response.practice.GrammarPointResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.service.practice.GrammarPointService;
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

class GrammarPointControllerTest {

    private final GrammarPointService grammarPoints = mock(GrammarPointService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new GrammarPointController(grammarPoints)).build();
    }

    @Test
    void listsActiveGrammarPointsFilteredByCefr() throws Exception {
        when(grammarPoints.activeGrammarPoints(CefrLevel.A2)).thenReturn(List.of(
                new GrammarPointResponse((short) 9, "PAST_SIMPLE", "Thì quá khứ đơn", "Past simple",
                        CefrLevel.A2, "Việc đã kết thúc trong quá khứ.", (short) 10,
                        new GrammarPointReferenceResponse("CEFRJ_GRAMMAR", List.of(new GrammarPointReferenceResponse.Item(
                                "65", "TA.PAST.do.AFF", "TENSE/ASPECT: PAST (lexical verbs)", "AFF. DEC.", "A1.3",
                                "A1-C1", "A1-C1")), null))));

        mvc.perform(get("/api/v1/grammar-points").queryParam("cefr", "A2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value(9))
                .andExpect(jsonPath("$.data[0].code").value("PAST_SIMPLE"))
                .andExpect(jsonPath("$.data[0].cefrLevel").value("A2"))
                .andExpect(jsonPath("$.data[0].sortOrder").value(10))
                .andExpect(jsonPath("$.data[0].reference.sourceCode").value("CEFRJ_GRAMMAR"))
                .andExpect(jsonPath("$.data[0].reference.items[0].code").value("TA.PAST.do.AFF"))
                .andExpect(jsonPath("$.data[0].reference.items[0].cefrj").value("A1.3"))
                .andExpect(jsonPath("$.data[0].reference.items[0].coreInventory").value("A1-C1"))
                .andExpect(jsonPath("$.data[0].reference.items[0].egp").value("A1-C1"));

        verify(grammarPoints).activeGrammarPoints(CefrLevel.A2);
    }

    @Test
    void rejectsAnUnknownCefrBeforeCallingTheService() throws Exception {
        mvc.perform(get("/api/v1/grammar-points").queryParam("cefr", "A3"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void endpointIsRestrictedToTheThreeApplicationRoles() {
        PreAuthorize security = GrammarPointController.class.getAnnotation(PreAuthorize.class);

        assertThat(security).isNotNull();
        assertThat(security.value()).isEqualTo("hasAnyRole('STUDENT', 'TEACHER', 'ADMIN')");
    }
}
