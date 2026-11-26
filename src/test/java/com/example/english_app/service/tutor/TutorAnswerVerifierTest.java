package com.example.english_app.service.tutor;

import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.port.LearnerDataPort.HardWord;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import com.example.english_app.service.tutor.port.LearnerDataPort.Mistake;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TutorAnswerVerifierTest {

    private final TutorAnswerVerifier verifier = new TutorAnswerVerifier(new ObjectMapper());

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
    void aCitationNumberTakenForAnIdOpensNothing() {
        // The model cited the conditional as [3] and then wrote id="3"; grammar point 3 exists but was not given.
        String raw = "Câu điều kiện loại 2 [3].\n<action type=\"OPEN_GRAMMAR\" id=\"3\">Câu điều kiện loại 2</action>";

        assertThat(verifier.verify(raw, sources, null).actions()).isEmpty();
    }

    @Test
    void theLearnersOwnExercisesAndWordsMayBeOpened() {
        LearnerSnapshot snapshot = new LearnerSnapshot("B1", 0.5, List.of(), List.of(),
                List.of(new Mistake(6, "Present perfect: experiences", "PRESENT_PERFECT", "q", "has went", "has gone")),
                Map.of(), 0, List.of(new HardWord(77, "routine", 3)), List.of());
        String raw = "<action type=\"OPEN_EXERCISE\" id=\"6\">Làm lại bài</action>"
                + "<action type=\"OPEN_VOCABULARY\" id=\"77\">Ôn từ routine</action>";

        assertThat(verifier.verify(raw, List.of(), snapshot).actions())
                .extracting(node -> node.get("id").asLong()).containsExactly(6L, 77L);
    }

    @Test
    void atMostThreeActionsAreKept() {
        List<RetrievedChunk> withWord = List.of(sources.get(0), sources.get(1), sources.get(2),
                chunk(KbSourceType.VOCABULARY, 77, null, null));
        String raw = "<action type=\"OPEN_GRAMMAR\" id=\"12\">a</action>"
                + "<action type=\"OPEN_GRAMMAR\" id=\"12\">duplicate</action>"
                + "<action type=\"OPEN_EXERCISE\" id=\"345\">b</action>"
                + "<action type=\"OPEN_MATERIAL\" id=\"41\">c</action>"
                + "<action type=\"OPEN_VOCABULARY\" id=\"77\">d</action>";

        ArrayNode actions = verifier.verify(raw, withWord, null).actions();

        assertThat(actions).extracting(node -> node.get("id").asLong()).containsExactly(12L, 345L, 41L);
    }

    @Test
    void theExerciseOnTheResultScreenMayBeOpenedButNoOtherUnseenOne() {
        String raw = "<action type=\"OPEN_EXERCISE\" id=\"900\">Làm lại bài</action>"
                + "<action type=\"OPEN_EXERCISE\" id=\"901\">Bài khác</action>";

        ArrayNode actions = verifier.verify(raw, sources, null, 900L).actions();

        assertThat(actions).extracting(node -> node.get("id").asLong()).containsExactly(900L);
    }

    @Test
    void citationNumbersWithoutASourceAreDroppedFromTheFinalText() {
        String raw = "Dùng have/has + V3 [1]. Ví dụ khác [7]. Xem thêm [2, 9].";

        assertThat(verifier.verify(raw, sources, null).content())
                .isEqualTo("Dùng have/has + V3 [1]. Ví dụ khác. Xem thêm [2].");
    }

    @Test
    void aMaterialPageTheModelWasNotShownIsDropped() {
        String raw = "<action type=\"OPEN_MATERIAL\" id=\"41\" page=\"4\">Trang 4</action>"
                + "<action type=\"OPEN_MATERIAL\" id=\"41\" page=\"30\">Trang 30</action>";
        List<RetrievedChunk> twoPages = List.of(chunk(KbSourceType.MATERIAL, 41, 7L, 4),
                new RetrievedChunk(99, KbSourceType.MATERIAL, 41, 41, null, 7L, "t41", 5, 6, null, null, "content",
                        TutorFileType.PPTX, 0.03));

        ArrayNode first = verifier.verify(raw.substring(0, raw.indexOf("<action", 1)), twoPages, null).actions();
        ArrayNode made = verifier.verify(raw.substring(raw.indexOf("<action", 1)), twoPages, null).actions();

        assertThat(first.get(0).get("page").asInt()).isEqualTo(4);
        assertThat(made.get(0).has("page")).isFalse();
        assertThat(made.get(0).get("courseId").asLong()).isEqualTo(7);
    }

    @Test
    void aCitedPageSaysWhatKindOfPageItIs() {
        List<RetrievedChunk> slides = List.of(new RetrievedChunk(1, KbSourceType.MATERIAL, 9, 41, 9L, 7L, "Unit 3",
                4, 4, null, null, "content", TutorFileType.PPTX, 0.03));

        ArrayNode citations = verifier.verify("Slide này nói về since/for [1].", slides, null).citations();

        assertThat(citations.get(0).get("page").asInt()).isEqualTo(4);
        assertThat(citations.get(0).get("unit").asText()).isEqualTo("SLIDE");
    }

    private static RetrievedChunk chunk(KbSourceType type, long refId, Long courseId, Integer page) {
        return new RetrievedChunk(refId, type, refId, refId, null, courseId, "t" + refId, page, page, "B1", null,
                "content", null, 0.03);
    }
}
