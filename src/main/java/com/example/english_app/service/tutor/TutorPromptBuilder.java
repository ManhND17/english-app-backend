package com.example.english_app.service.tutor;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.TutorMessageRole;
import com.example.english_app.entity.enums.TutorPageUnit;
import com.example.english_app.entity.tutor.TutorMessage;
import com.example.english_app.repository.tutor.KbSourceType;
import com.example.english_app.repository.tutor.RetrievedChunk;
import com.example.english_app.service.tutor.TutorLlmClient.Budget;
import com.example.english_app.service.tutor.TutorLlmClient.Request;
import com.example.english_app.service.tutor.TutorLlmClient.Turn;
import com.example.english_app.service.tutor.port.ExercisePort;
import com.example.english_app.service.tutor.port.LearnerDataPort.LearnerSnapshot;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class TutorPromptBuilder {

    private static final int SOURCE_CHARS = 3000;
    private static final int HISTORY_MESSAGE_CHARS = 1500;
    static final String UNSOLVED = "bài người hỏi chưa nộp, đã ẩn đáp án";
    private static final String ANSWER_LINE = "\nĐáp án đúng: ";
    private static final String GRAMMAR_LINE = "\nĐiểm ngữ pháp: ";

    private final String system = load("system.st");
    private final String summary = load("summary.st");
    private final String summaryPart = load("summary_part.st");
    private final String conversationSummary = load("conversation_summary.st");

    /**
     * What the answer may draw on besides the question.
     *
     * @param resultItem the result-screen item the question is about, or null
     * @param unsolvedExercises exercises among the sources the student has not submitted: their answers are withheld
     */
    public record AskContext(TutorUser user, LearnerSnapshot snapshot, String documentTitle, boolean hasAttachments,
            String conversationSummary, List<TutorMessage> history, List<RetrievedChunk> sources,
            ExercisePort.ResultItem resultItem, Set<Long> unsolvedExercises) {
    }

    public Request ask(AskContext context, String question) {
        String systemText = system
                .replace("{role}", roleInstructions(context.user(), context.snapshot()))
                .replace("{mode}", modeInstructions(context))
                .replace("{summary}", TutorText.blank(context.conversationSummary()) ? ""
                        : "Tóm tắt các lượt trước của cuộc trò chuyện (dữ liệu):\n" + context.conversationSummary());
        List<Turn> turns = new ArrayList<>();
        for (TutorMessage message : context.history()) {
            turns.add(new Turn(message.getRole() == TutorMessageRole.ASSISTANT,
                    TutorText.shorten(message.getContent(), HISTORY_MESSAGE_CHARS)));
        }
        StringBuilder last = new StringBuilder("TÀI LIỆU:\n");
        last.append(context.sources().isEmpty() ? "(không có tài liệu phù hợp)\n"
                : sources(context.sources(), context.unsolvedExercises()));
        if (context.resultItem() != null) {
            last.append("\nCÂU NGƯỜI HỎI ĐANG XEM (dữ liệu, bài đã nộp):\n").append(resultItem(context.resultItem()));
        }
        if (context.user().student() && context.snapshot() != null) {
            last.append("\nDỮ LIỆU HỌC CỦA BẠN:\n").append(snapshot(context.snapshot()));
        }
        last.append("\nCÂU HỎI:\n").append(question);
        turns.add(new Turn(false, last.toString()));
        return new Request(systemText.strip(), mergeSameRole(turns), true, Budget.ANSWER);
    }

    public Request summary(Role role, String title, String text, TutorPageUnit unit) {
        return new Request(summary.replace("{audience}", audience(role)).replace("{unit}", unit.word()),
                List.of(new Turn(false, "Tên tài liệu: " + title + "\n\nTÀI LIỆU:\n" + text)), true, Budget.SUMMARY);
    }

    public Request summaryPart(String pages, String text) {
        return new Request(summaryPart.replace("{pages}", pages), List.of(new Turn(false, "TÀI LIỆU:\n" + text)),
                false, Budget.SUMMARY);
    }

    public Request summaryFromParts(Role role, String title, List<String> parts, TutorPageUnit unit) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            text.append("[[phần ").append(i + 1).append("]]\n").append(parts.get(i)).append("\n\n");
        }
        return new Request(summary.replace("{audience}", audience(role)).replace("{unit}", unit.word())
                + "\nKhối TÀI LIỆU ở đây là các bản tóm tắt từng phần của tài liệu, đã ghi sẵn số trang.",
                List.of(new Turn(false, "Tên tài liệu: " + title + "\n\nTÀI LIỆU:\n" + text)), true,
                Budget.SUMMARY);
    }

    public Request conversationSummary(String previous, List<TutorMessage> messages) {
        StringBuilder text = new StringBuilder();
        if (!TutorText.blank(previous)) {
            text.append("Bản tóm tắt trước:\n").append(previous).append("\n\n");
        }
        for (TutorMessage message : messages) {
            text.append(message.getRole() == TutorMessageRole.USER ? "Người học: " : "Gia sư: ")
                    .append(TutorText.shorten(message.getContent(), HISTORY_MESSAGE_CHARS)).append('\n');
        }
        return new Request(conversationSummary, List.of(new Turn(false, text.toString())), false, Budget.ANSWER);
    }

    static String sourceLabel(RetrievedChunk chunk) {
        return switch (chunk.sourceType()) {
            case GRAMMAR_POINT -> "Ngữ pháp id=" + chunk.refId() + level(chunk);
            case EXERCISE_ITEM -> "Bài luyện id=" + chunk.refId() + level(chunk);
            case VOCABULARY -> "Từ vựng id=" + chunk.refId() + level(chunk);
            case MATERIAL -> "Tài liệu khóa học id=" + chunk.refId() + " «" + chunk.title() + "»" + pages(chunk);
            case ATTACHMENT -> "File đính kèm «" + chunk.title() + "»" + pages(chunk);
        };
    }

    private static String sources(List<RetrievedChunk> sources, Set<Long> unsolvedExercises) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < sources.size(); i++) {
            RetrievedChunk chunk = sources.get(i);
            boolean unsolved = chunk.sourceType() == KbSourceType.EXERCISE_ITEM
                    && unsolvedExercises.contains(chunk.refId());
            text.append('[').append(i + 1).append("] (").append(sourceLabel(chunk))
                    .append(unsolved ? " · " + UNSOLVED : "").append(")\n")
                    .append(TutorText.shorten(unsolved ? withoutAnswer(chunk.content()) : chunk.content(),
                            SOURCE_CHARS))
                    .append("\n\n");
        }
        return text.toString();
    }

    /**
     * An exercise item as indexed (KnowledgeIndexer.exerciseContent) without its answer and explanation, which run
     * from "Đáp án đúng:" to the grammar point line or the end.
     */
    static String withoutAnswer(String content) {
        int answer = content.indexOf(ANSWER_LINE);
        if (answer < 0) {
            return content;
        }
        int grammar = content.indexOf(GRAMMAR_LINE, answer);
        return content.substring(0, answer) + (grammar < 0 ? "" : content.substring(grammar));
    }

    private static String resultItem(ExercisePort.ResultItem item) {
        StringBuilder text = new StringBuilder();
        text.append("- Bài luyện id=").append(item.exerciseId()).append(" «").append(item.exerciseTitle()).append('»');
        if (item.grammarName() != null) {
            text.append(" (").append(item.grammarName()).append(')');
        }
        text.append("\n- Câu: ").append(item.question())
                .append("\n- Người hỏi trả lời: \"").append(item.answer() == null ? "" : item.answer()).append('"')
                .append(item.correct() ? " (đúng)" : " (sai)")
                .append("\n- Đáp án đúng: \"").append(item.correctAnswer()).append('"');
        if (!TutorText.blank(item.explanation())) {
            text.append("\n- Lời giải: ").append(item.explanation());
        }
        return text.append('\n').toString();
    }

    private static String level(RetrievedChunk chunk) {
        return chunk.cefr() == null ? "" : " · " + chunk.cefr();
    }

    private static String pages(RetrievedChunk chunk) {
        if (chunk.pageFrom() == null) {
            return "";
        }
        String unit = " · " + chunk.unit().word() + " ";
        if (chunk.pageTo() == null || chunk.pageTo().equals(chunk.pageFrom())) {
            return unit + chunk.pageFrom();
        }
        return unit + chunk.pageFrom() + "–" + chunk.pageTo();
    }

    static String snapshot(LearnerSnapshot s) {
        StringBuilder text = new StringBuilder();
        text.append("- Trình độ: ").append(s.cefr() == null ? "chưa xác định" : s.cefr());
        if (s.overallMastery() != null) {
            text.append("; mức thành thạo chung: ").append(percent(s.overallMastery()));
        }
        text.append('\n');
        if (!s.weakestSkills().isEmpty()) {
            text.append("- Kỹ năng yếu nhất: ").append(s.weakestSkills().stream()
                    .map(skill -> skill.skill() + " " + percent(skill.mastery()))
                    .collect(Collectors.joining(", "))).append('\n');
        }
        if (!s.grammarErrors().isEmpty()) {
            text.append("- Điểm ngữ pháp hay sai (30 ngày): ").append(s.grammarErrors().stream()
                    .map(error -> error.code() + " (" + error.name() + ") sai " + error.wrong() + "/" + error.total())
                    .collect(Collectors.joining("; "))).append('\n');
        }
        if (!s.recentMistakes().isEmpty()) {
            text.append("- Câu làm sai gần đây:\n");
            s.recentMistakes().forEach(mistake -> text.append("  * Bài luyện id=").append(mistake.exerciseId())
                    .append(" «").append(mistake.exerciseTitle()).append('»')
                    .append(mistake.grammarCode() == null ? "" : " (" + mistake.grammarCode() + ")")
                    .append(": ").append(mistake.question())
                    .append(" — đã trả lời \"").append(mistake.answer() == null ? "" : mistake.answer())
                    .append("\", đáp án đúng \"").append(mistake.correctAnswer()).append("\"\n"));
        }
        if (!s.wordsByStatus().isEmpty()) {
            text.append("- Từ vựng: ").append(s.wordsByStatus().entrySet().stream()
                    .map(entry -> entry.getKey() + " " + entry.getValue()).collect(Collectors.joining(", ")))
                    .append("; ").append(s.wordsDue()).append(" từ đến hạn ôn\n");
        }
        if (!s.hardestWords().isEmpty()) {
            text.append("- Từ hay sai: ").append(s.hardestWords().stream()
                    .map(word -> "Từ vựng id=" + word.vocabularyId() + " \"" + word.word() + "\" (sai "
                            + word.incorrectCount() + " lần)")
                    .collect(Collectors.joining(", "))).append('\n');
        }
        if (!s.todayPlan().isEmpty()) {
            text.append("- Kế hoạch hôm nay: ").append(s.todayPlan().stream()
                    .map(item -> item.title() + " (" + item.status() + ")").collect(Collectors.joining("; ")))
                    .append('\n');
        }
        return text.toString();
    }

    private static String percent(double value) {
        double scaled = value <= 1 ? value * 100 : value;
        return String.format(Locale.ROOT, "%.0f%%", scaled);
    }

    private static String roleInstructions(TutorUser user, LearnerSnapshot snapshot) {
        return switch (user.role()) {
            case STUDENT -> "Người hỏi là học viên, trình độ hiện tại "
                    + (snapshot == null || snapshot.cefr() == null ? "chưa xác định" : snapshot.cefr())
                    + ". Giải thích vừa sức trình độ này. Khi được hỏi về lỗi sai, kỹ năng yếu, tiến độ từ vựng, "
                    + "kế hoạch hôm nay hoặc nên ôn gì, trả lời dựa trên khối DỮ LIỆU HỌC CỦA BẠN và nhắc đúng câu "
                    + "sai thật của người hỏi.";
            case TEACHER -> "Người hỏi là giáo viên. Với câu hỏi về cách giải thích một điểm kiến thức, trả lời theo ba "
                    + "phần ngắn: **Giải thích cho học viên**, **Lỗi hay gặp**, **Bài luyện nên giao** (nếu có nguồn). Bạn không có dữ liệu học tập của học viên nào; nếu được hỏi về "
                    + "một học viên cụ thể, hướng người hỏi sang dashboard khóa học.";
            case ADMIN -> "Người hỏi là quản trị viên. Trả lời về kiến thức tiếng Anh và nội dung kho học liệu. "
                    + "Bạn không có dữ liệu học tập của học viên nào; nếu được hỏi về một học viên cụ thể, hướng "
                    + "người hỏi sang dashboard quản trị.";
        };
    }

    private static String modeInstructions(AskContext context) {
        List<String> lines = new ArrayList<>();
        if (context.documentTitle() != null) {
            lines.add("Cuộc trò chuyện này gắn với tài liệu khóa học «" + context.documentTitle()
                    + "». Trả lời dựa trên các đoạn của tài liệu trong khối TÀI LIỆU, ghi vị trí (trang, slide hoặc đoạn) khi "
                    + "trích, đúng như ghi trong khối TÀI LIỆU.");
        }
        if (context.resultItem() != null) {
            lines.add("Người hỏi đang xem kết quả một câu trong bài đã nộp (khối CÂU NGƯỜI HỎI ĐANG XEM). Giải thích "
                    + "vì sao đáp án đúng là đúng" + (context.resultItem().correct() ? "" : " và câu trả lời của họ sai ở đâu")
                    + ", dựa trên lời giải và khối TÀI LIỆU; gợi ý một bài luyện tương tự nếu có.");
        }
        if (!context.unsolvedExercises().isEmpty()) {
            lines.add("Nguồn ghi «" + UNSOLVED + "» là bài người hỏi chưa làm: không nói đáp án hay lời giải của câu "
                    + "đó, kể cả khi được hỏi thẳng; chỉ gợi ý quy tắc hoặc cách nghĩ để họ tự làm.");
        }
        if (context.hasAttachments()) {
            lines.add("Người hỏi đã gửi file vào cuộc trò chuyện. Câu hỏi về file thì trả lời dựa trên các đoạn "
                    + "«File đính kèm» trong khối TÀI LIỆU, ghi vị trí (trang, slide hoặc đoạn) khi trích.");
        }
        return String.join("\n", lines);
    }

    private static String audience(Role role) {
        return role == Role.STUDENT ? "học viên" : "giáo viên";
    }

    /** Gemini expects user and model turns to alternate; a cancelled or failed answer can break that. */
    static List<Turn> mergeSameRole(List<Turn> turns) {
        List<Turn> merged = new ArrayList<>();
        for (Turn turn : turns) {
            if (turn.text() == null || turn.text().isBlank()) {
                continue;
            }
            if (!merged.isEmpty() && merged.getLast().fromModel() == turn.fromModel()) {
                Turn previous = merged.removeLast();
                merged.add(new Turn(turn.fromModel(), previous.text() + "\n\n" + turn.text()));
            } else {
                merged.add(turn);
            }
        }
        if (!merged.isEmpty() && merged.getFirst().fromModel()) {
            merged.removeFirst();
        }
        return merged;
    }

    private static String load(String name) {
        try {
            return new ClassPathResource("prompts/tutor/" + name).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing tutor prompt " + name, e);
        }
    }
}
