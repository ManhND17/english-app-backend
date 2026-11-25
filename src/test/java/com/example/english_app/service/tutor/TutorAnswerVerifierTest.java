package com.example.english_app.service.tutor;

import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TutorAnswerVerifierTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TutorAnswerVerifier verifier = new TutorAnswerVerifier(jdbc, new ObjectMapper());

    private final List<RetrievedChunk> sources = List.of(
            chunk(KbSourceType.GRAMMAR_POINT, 12, null, null),
            chunk(KbSourceType.EXERCISE_ITEM, 345, null, null),
            chunk(KbSourceType.MATERIAL, 41, 7L, 4));

    @Test
    void actionTagsAreRemovedFromTheVisibleText() {
        String raw = "Dùng have/has + V3 [1].\n<action type=\"OPEN_GRAMMAR\" id=\"12\">Xem lại</action>";

        assertThat(TutorAnswerVerifier.visible(raw)).isEqualTo("Dùng have/has + V3 [1].");
    }

    @Test
    void aTagThatHasOnlyStartedStreamingIsHeldBack() {
        assertThat(TutorAnswerVerifier.visible("Xong rồi.\n<act")).isEqualTo("Xong rồi.\n");
        assertThat(TutorAnswerVerifier.visible("a < b")).isEqualTo("a < b");
    }

    @Test
    void citationsKeepOnlyNumbersOfSourcesThatWereGiven() {
        ArrayNode citations = verifier.verify("Theo [1] và [3, 9] cùng [2][7].", sources, null).citations();

        assertThat(citations).extracting(node -> node.get("n").asInt()).containsExactly(1, 2, 3);
        assertThat(citations.get(2).get("courseId").asLong()).isEqualTo(7);
        assertThat(citations.get(2).get("page").asInt()).isEqualTo(4);
    }

    @Test
    void actionsWithInventedIdsAreDropped() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(999L))).thenReturn(0);
        String raw = "Ok.\n<action type=\"OPEN_EXERCISE\" id=\"345\">Luyện tập</action>"
                + "<action type=\"OPEN_EXERCISE\" id=\"999\">Bịa</action>"
                + "<action type=\"OPEN_MATERIAL\" id=\"41\" page=\"4\">Mở trang 4</action>"
                + "<action type=\"OPEN_MATERIAL\" id=\"55\">Tài liệu khóa khác</action>"
                + "<action type=\"DELETE_ACCOUNT\" id=\"1\">Xóa</action>";

        ArrayNode actions = verifier.verify(raw, sources, null).actions();

        assertThat(actions).extracting(node -> node.get("type").asText() + ":" + node.get("id").asLong())
                .containsExactly("OPEN_EXERCISE:345", "OPEN_MATERIAL:41");
        assertThat(actions.get(1).get("page").asInt()).isEqualTo(4);
        assertThat(actions.get(1).get("courseId").asLong()).isEqualTo(7);
    }

    @Test
    void atMostThreeActionsAreKept() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(77L))).thenReturn(1);
        String raw = "<action type=\"OPEN_GRAMMAR\" id=\"12\">a</action>"
                + "<action type=\"OPEN_GRAMMAR\" id=\"12\">duplicate</action>"
                + "<action type=\"OPEN_EXERCISE\" id=\"345\">b</action>"
                + "<action type=\"OPEN_MATERIAL\" id=\"41\">c</action>"
                + "<action type=\"OPEN_VOCABULARY\" id=\"77\">d</action>";

        ArrayNode actions = verifier.verify(raw, sources, null).actions();

        assertThat(actions).extracting(node -> node.get("id").asLong()).containsExactly(12L, 345L, 41L);
    }

    private static RetrievedChunk chunk(KbSourceType type, long refId, Long courseId, Integer page) {
        return new RetrievedChunk(refId, type, refId, refId, null, courseId, "t" + refId, page, page, "B1", null,
                "content", 0.03);
    }
}
