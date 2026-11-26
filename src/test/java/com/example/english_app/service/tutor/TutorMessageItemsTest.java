package com.example.english_app.service.tutor;

import com.example.english_app.dto.response.tutor.TutorActionResponse;
import com.example.english_app.dto.response.tutor.TutorCitationResponse;
import com.example.english_app.entity.enums.TutorActionType;
import com.example.english_app.entity.enums.TutorPageUnit;
import com.example.english_app.repository.tutor.KbSourceType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** REST returns the stored citations/actions typed, with the same JSON as the realtime events. */
class TutorMessageItemsTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void storedCitationsKeepTheirJsonWhenTyped() throws Exception {
        JsonNode stored = mapper.readTree("""
                [{"n":1,"sourceType":"GRAMMAR_POINT","sourceId":12,"title":"Present perfect"},
                 {"n":2,"sourceType":"MATERIAL","sourceId":7,"courseId":3,"title":"Unit 5","page":4,"unit":"SLIDE"}]
                """);

        var citations = TutorCitationResponse.list(stored, mapper);

        assertThat(citations).containsExactly(
                new TutorCitationResponse(1, KbSourceType.GRAMMAR_POINT, 12, null, "Present perfect", null, null),
                new TutorCitationResponse(2, KbSourceType.MATERIAL, 7, 3L, "Unit 5", 4, TutorPageUnit.SLIDE));
        assertThat(mapper.readTree(mapper.writeValueAsString(citations))).isEqualTo(stored);
    }

    @Test
    void actionsAreTypedAndAMissingListIsEmpty() throws Exception {
        JsonNode stored = mapper.readTree("""
                [{"type":"OPEN_EXERCISE","id":345,"label":"Luyện 10 câu"}]""");

        assertThat(TutorActionResponse.list(stored, mapper)).containsExactly(
                new TutorActionResponse(TutorActionType.OPEN_EXERCISE, 345, "Luyện 10 câu", null, null, null));
        assertThat(mapper.readTree(mapper.writeValueAsString(TutorActionResponse.list(stored, mapper))))
                .isEqualTo(stored);
        assertThat(TutorActionResponse.list(null, mapper)).isEmpty();
        assertThat(TutorCitationResponse.list(null, mapper)).isEmpty();
    }
}
