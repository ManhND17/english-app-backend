package com.example.english_app.service.tutor;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.TutorLlmClient.Request;
import com.example.english_app.service.tutor.TutorLlmClient.Turn;
import com.example.english_app.service.tutor.TutorPromptBuilder.AskContext;
import com.example.english_app.service.tutor.port.ExercisePort;
import com.example.english_app.service.tutor.port.LearnerDataPort.GrammarErrors;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import com.example.english_app.service.tutor.port.LearnerDataPort.Mistake;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TutorPromptBuilderTest {

    private final TutorPromptBuilder builder = new TutorPromptBuilder();

    private final LearnerSnapshot snapshot = new LearnerSnapshot("B1", 0.62, List.of(),
            List.of(new GrammarErrors("PRESENT_PERFECT", "Thì hiện tại hoàn thành", 4, 10)),
            List.of(new Mistake(345, "Since and for", "PRESENT_PERFECT", "I ___ here since 2020.", "am living",
                    "have lived")),
            Map.of("LEARNING", 5), 2, List.of(), List.of());

    private final List<RetrievedChunk> sources = List.of(new RetrievedChunk(1, KbSourceType.MATERIAL, 9, 41, 9L, 7L,
            "Unit 3.pdf", 4, 5, null, null, "Present perfect with since and for", TutorFileType.PDF, 0.03));

    @Test
    void aStudentsQuestionCarriesTheirOwnMistakes() {
        Request request = builder.ask(context(Role.STUDENT, snapshot), "Vì sao tôi hay sai since/for?");

        String question = request.contents().getLast().text();
        assertThat(question).contains("DỮ LIỆU HỌC CỦA BẠN", "Bài luyện id=345", "am living", "have lived");
        assertThat(request.system()).contains("trình độ hiện tại B1");
    }

    @Test
    void teachersAndAdministratorsNeverGetLearnerData() {
        for (Role role : List.of(Role.TEACHER, Role.ADMIN)) {
            Request request = builder.ask(context(role, snapshot), "Học viên A hay sai gì?");

            assertThat(request.contents().getLast().text()).as(role.name())
                    .doesNotContain("DỮ LIỆU HỌC CỦA BẠN", "am living");
            assertThat(request.system()).as(role.name()).contains("dashboard");
        }
    }

    @Test
    void anUnsubmittedExerciseReachesTheModelWithoutItsAnswer() {
        String indexed = KnowledgeIndexer.exerciseContent(345, "Since and for", "[\"I ___ here since 2020.\"]", "[]",
                "have lived", "Dùng present perfect với since.", "Present perfect");
        RetrievedChunk exercise = new RetrievedChunk(3, KbSourceType.EXERCISE_ITEM, 4410, 345, null, null,
                "Since and for", null, null, "B1", null, indexed, null, 0.03);
        AskContext context = new AskContext(new TutorUser(5, Role.STUDENT), snapshot, null, false, null, List.of(),
                List.of(exercise), null, Set.of(345L));

        Request request = builder.ask(context, "Câu này đáp án là gì?");

        assertThat(request.contents().getLast().text())
                .contains("I ___ here since 2020.", "Điểm ngữ pháp: Present perfect", TutorPromptBuilder.UNSOLVED)
                .doesNotContain("Đáp án đúng: have lived", "Dùng present perfect với since.");
        assertThat(request.system()).contains("không nói đáp án");
    }

    @Test
    void aResultScreenQuestionCarriesTheItemFromTheDatabase() {
        ExercisePort.ResultItem item = new ExercisePort.ResultItem(345, "Since and for", "Present perfect",
                "I ___ here since 2020.", "am living", "have lived", false, "Since + mốc thời gian dùng present perfect.");
        AskContext context = new AskContext(new TutorUser(5, Role.STUDENT), snapshot, null, false, null, List.of(),
                List.of(), item, Set.of());

        Request request = builder.ask(context, "Sao mình sai câu này?");

        assertThat(request.contents().getLast().text()).contains("CÂU NGƯỜI HỎI ĐANG XEM", "Bài luyện id=345",
                "\"am living\" (sai)", "Đáp án đúng: \"have lived\"", "Since + mốc thời gian");
        assertThat(request.system()).contains("câu trả lời của họ sai ở đâu");
    }

    @Test
    void aWordDocumentHasSectionsNotPages() {
        RetrievedChunk docx = new RetrievedChunk(2, KbSourceType.ATTACHMENT, 70, 70, 70L, null, "notes.docx", 3, 3,
                null, null, "text", TutorFileType.DOCX, 0.03);

        assertThat(TutorPromptBuilder.sourceLabel(docx)).isEqualTo("File đính kèm «notes.docx» · đoạn 3");
    }

    @Test
    void sourcesAreNumberedWithTheirPages() {
        Request request = builder.ask(context(Role.TEACHER, null), "Slide 4 nói gì?");

        assertThat(request.contents().getLast().text())
                .contains("[1] (Tài liệu khóa học id=41 «Unit 3.pdf» · trang 4–5)");
    }

    @Test
    void historyAlternatesBetweenUserAndModel() {
        List<Turn> merged = TutorPromptBuilder.mergeSameRole(List.of(
                new Turn(true, "orphan answer"),
                new Turn(false, "q1"),
                new Turn(false, "q2"),
                new Turn(true, ""),
                new Turn(true, "a2")));

        assertThat(merged).extracting(Turn::fromModel).containsExactly(false, true);
        assertThat(merged.getFirst().text()).isEqualTo("q1\n\nq2");
    }

    private AskContext context(Role role, LearnerSnapshot learner) {
        return new AskContext(new TutorUser(5, role), learner, null, false, null, List.of(), sources, null, Set.of());
    }
}
