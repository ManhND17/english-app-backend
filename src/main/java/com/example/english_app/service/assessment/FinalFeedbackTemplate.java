package com.example.english_app.service.assessment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.HashMap;
import java.util.Map;

/**
 * Feedback written from the numbers alone (spec §5.3 "bản dự phòng"): used when the AI fails, times out or returns
 * something invalid, so a report always has content. Same shape as the AI feedback:
 * {@code {"summary": "...", "strengths": [{"skill","text"}], "weaknesses": [{"skill","text","advice"}]}}.
 */
public final class FinalFeedbackTemplate {

    static final Map<String, String> SKILL_NAMES = Map.of(
            "VOCABULARY", "Từ vựng",
            "GRAMMAR", "Ngữ pháp",
            "READING", "Đọc",
            "LISTENING", "Nghe",
            "PRONUNCIATION", "Phát âm",
            "SPEAKING", "Nói");

    /** One thing to do in the app per skill. */
    static final Map<String, String> ADVICE = Map.of(
            "VOCABULARY", "Ôn từ đến hạn mỗi ngày trong mục Ôn tập và chơi mini game theo chủ đề.",
            "GRAMMAR", "Làm thêm bài Ngữ pháp ở mục Luyện kỹ năng, bắt đầu từ chủ điểm của bậc hiện tại.",
            "READING", "Làm thêm bài Đọc ở mục Luyện kỹ năng, mỗi ngày một bài ngắn.",
            "LISTENING", "Làm thêm bài Nghe ở mục Luyện kỹ năng, nghe lại đoạn khó trước khi xem đáp án.",
            "PRONUNCIATION", "Luyện các âm điểm thấp ở mục Phát âm IPA, mỗi âm vài lần mỗi ngày.",
            "SPEAKING", "Luyện nói với AI theo các tình huống của bậc hiện tại.");

    private FinalFeedbackTemplate() {
    }

    /**
     * @param items         report skill items (final_assessment_design.md §4.1)
     * @param overview      report overview
     * @param cefrBefore    null when there is no placement result
     */
    public static ObjectNode write(ObjectMapper objectMapper, JsonNode items, JsonNode overview, JsonNode strengths,
                                   JsonNode weaknesses, String cefrBefore, String cefrAfter) {
        Map<String, JsonNode> bySkill = new HashMap<>();
        items.forEach(item -> bySkill.put(item.path("skill").asText(), item));

        ObjectNode feedback = objectMapper.createObjectNode();
        feedback.put("summary", summary(overview, cefrBefore, cefrAfter));

        ArrayNode strengthItems = feedback.putArray("strengths");
        strengths.forEach(skill -> strengthItems.addObject()
                .put("skill", skill.asText())
                .put("text", strengthText(skill.asText(), bySkill.get(skill.asText()))));

        ArrayNode weaknessItems = feedback.putArray("weaknesses");
        weaknesses.forEach(skill -> weaknessItems.addObject()
                .put("skill", skill.asText())
                .put("text", weaknessText(skill.asText(), bySkill.get(skill.asText())))
                .put("advice", ADVICE.getOrDefault(skill.asText(), "Luyện tập kỹ năng này thường xuyên hơn.")));
        return feedback;
    }

    private static String summary(JsonNode overview, String before, String after) {
        String level = before == null || before.equals(after)
                ? "Trình độ chung của bạn hiện ở mức " + after + "."
                : "Trình độ chung của bạn đã thay đổi từ " + before + " lên " + after + ".";
        if (before != null && levelRank(after) < levelRank(before)) {
            level = "Trình độ chung của bạn hiện ở mức " + after + ", thấp hơn mức " + before + " lúc bắt đầu.";
        }
        long minutes = overview.path("studyMinutes").asLong();
        long days = overview.path("activeDays").asLong();
        String effort = minutes > 0
                ? " Trong lộ trình vừa qua, bạn đã học " + minutes + " phút trong " + days + " ngày."
                : "";
        return level + effort + " Hãy xem các điểm mạnh và điểm cần cải thiện bên dưới để chọn lộ trình tiếp theo.";
    }

    private static String strengthText(String skill, JsonNode item) {
        String name = SKILL_NAMES.getOrDefault(skill, skill);
        if (item == null) {
            return "Kỹ năng " + name + " là một điểm mạnh của bạn.";
        }
        String after = item.path("cefrAfter").asText(null);
        String before = item.path("cefrBefore").asText(null);
        String text = before != null && after != null && !before.equals(after)
                ? "Kỹ năng " + name + " tăng từ " + before + " lên " + after + "."
                : "Kỹ năng " + name + " đạt mức " + after + ", ngang hoặc cao hơn trình độ chung.";
        return text + lowEvidence(item);
    }

    private static String weaknessText(String skill, JsonNode item) {
        String name = SKILL_NAMES.getOrDefault(skill, skill);
        if (item == null) {
            return "Kỹ năng " + name + " cần được luyện thêm.";
        }
        String after = item.path("cefrAfter").asText(null);
        String before = item.path("cefrBefore").asText(null);
        String text = before != null && before.equals(after)
                ? "Kỹ năng " + name + " vẫn ở mức " + after + " như lúc bắt đầu."
                : "Kỹ năng " + name + " đang ở mức " + after + ", thấp hơn các kỹ năng khác.";
        return text + lowEvidence(item);
    }

    private static String lowEvidence(JsonNode item) {
        return item.path("lowEvidence").asBoolean() ? " (ít dữ liệu luyện tập)" : "";
    }

    private static int levelRank(String level) {
        return level == null ? -1 : "A1 A2 B1 B2 C1 C2".indexOf(level) / 3;
    }
}
