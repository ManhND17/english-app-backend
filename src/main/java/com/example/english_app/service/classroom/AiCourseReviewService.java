package com.example.english_app.service.classroom;

import com.example.english_app.entity.classroom.CourseReview;
import com.example.english_app.entity.enums.CourseReviewStatus;
import com.example.english_app.repository.classroom.CourseReviewRepository;
import com.example.english_app.service.integration.AiTextService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiCourseReviewService {

    private final CourseReviewRepository courseReviewRepository;
    private final CourseReviewStatsService courseReviewStatsService;
    private final AiTextService aiTextService;
    private final ObjectMapper objectMapper;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AiDraftReviewPayload {
        private Short overallRating;
        private Map<String, Integer> skillRatings;
        private String commentText;
    }

    @Transactional
    public CourseReview generateDraftReview(CourseReview review) {
        if (review.getStatus() == CourseReviewStatus.PUBLISHED) {
            return review;
        }

        // 1. Ensure stats snapshot is populated
        Map<String, Object> stats = review.getStatsSnapshot();
        if (stats == null || stats.isEmpty()) {
            stats = courseReviewStatsService.aggregatePeriodStats(
                    review.getCourse().getId(),
                    review.getStudent().getId(),
                    review.getPeriodStart(),
                    review.getPeriodEnd()
            );
            review.setStatsSnapshot(stats);
        }

        // 2. Draft review via AI (or deterministic template fallback)
        AiDraftReviewPayload draft = draftWithAi(review, stats);

        review.setOverallRating(draft.getOverallRating());
        review.setSkillRatings(draft.getSkillRatings());
        review.setCommentText(draft.getCommentText());
        review.setAiDraft(true);
        review.setStatus(CourseReviewStatus.DRAFT);

        return courseReviewRepository.save(review);
    }

    private AiDraftReviewPayload draftWithAi(CourseReview review, Map<String, Object> stats) {
        String studentName = review.getStudent() != null ? review.getStudent().getFullName() : "Học viên";
        String courseName = review.getCourse() != null ? review.getCourse().getName() : "Khóa học";
        String periodDesc = switch (review.getPeriodType()) {
            case WEEK -> "Tuần " + review.getPeriodIndex();
            case BLOCK -> "Khối " + review.getPeriodIndex() + " (4 tuần)";
            case FINAL -> "Tổng kết cuối khóa";
        };

        int total = getInt(stats, "totalAssignments", 0);
        int submitted = getInt(stats, "submittedCount", 0);
        int late = getInt(stats, "lateCount", 0);
        int missing = getInt(stats, "missingCount", 0);
        Double avgScore = getDouble(stats, "averageScore");
        int activeDays = getInt(stats, "activeDays", 0);

        String prompt = String.format(
                "Bạn là giáo viên tiếng Anh nhiệt huyết, chuyên môn cao. Hãy viết nhận xét định kỳ cho học viên '%s' trong khóa học '%s', giai đoạn '%s'.\n" +
                        "Dữ liệu học tập thực tế của học viên trong kỳ:\n" +
                        "- Tổng số bài tập được giao: %d\n" +
                        "- Số bài đã hoàn thành: %d (trong đó nộp trễ: %d bài, chưa làm: %d bài)\n" +
                        "- Điểm trung bình các bài tập: %s/100\n" +
                        "- Số ngày có học tập: %d ngày\n\n" +
                        "Yêu cầu:\n" +
                        "1. overallRating: điểm tổng thể từ 1 đến 5 sao (integer).\n" +
                        "2. skillRatings: JSON map kỹ năng (VOCABULARY, READING, LISTENING, SPEAKING, PRONUNCIATION, GRAMMAR) với mức điểm từ 1 đến 5 sao.\n" +
                        "3. commentText: đoạn nhận xét tiếng Việt chuẩn mực, chi tiết (khoảng 3-4 đoạn ngắn) gồm: " +
                        "Đánh giá thái độ và nề nếp học tập; Điểm mạnh nổi trội; Điểm còn thiếu sót và lời khuyên rèn luyện cụ thể cho kỳ tiếp theo.\n\n" +
                        "Trả về DUY NHẤT một chuỗi JSON hợp lệ không có markdown code fence:\n" +
                        "{\n" +
                        "  \"overallRating\": 4,\n" +
                        "  \"skillRatings\": {\"VOCABULARY\": 4, \"SPEAKING\": 3, \"PRONUNCIATION\": 4, \"READING\": 4, \"LISTENING\": 3, \"GRAMMAR\": 4},\n" +
                        "  \"commentText\": \"...\"\n" +
                        "}",
                studentName, courseName, periodDesc, total, submitted, late, missing,
                avgScore != null ? String.format("%.1f", avgScore) : "Chưa có điểm", activeDays
        );

        try {
            // Attempt AI generation
            com.fasterxml.jackson.databind.JsonNode node = aiTextService.generateFinalFeedback(prompt);
            if (node != null && node.has("overallRating") && node.has("commentText")) {
                int overallRating = node.path("overallRating").asInt(4);
                String commentText = node.path("commentText").asText();
                Map<String, Integer> skillRatings = new LinkedHashMap<>();
                if (node.has("skillRatings") && node.path("skillRatings").isObject()) {
                    node.path("skillRatings").fields().forEachRemaining(entry -> {
                        skillRatings.put(entry.getKey(), entry.getValue().asInt(overallRating));
                    });
                }
                AiDraftReviewPayload parsed = AiDraftReviewPayload.builder()
                        .overallRating((short) overallRating)
                        .skillRatings(skillRatings)
                        .commentText(commentText)
                        .build();
                normalizeRatings(parsed);
                return parsed;
            }
        } catch (Exception ex) {
            log.warn("AI review generation failed, falling back to heuristic template: {}", ex.getMessage());
        }

        // High quality rule-based fallback
        return buildRuleBasedDraft(studentName, periodDesc, total, submitted, late, missing, avgScore, activeDays, stats);
    }

    private void normalizeRatings(AiDraftReviewPayload payload) {
        if (payload.getOverallRating() == null || payload.getOverallRating() < 1) {
            payload.setOverallRating((short) 1);
        } else if (payload.getOverallRating() > 5) {
            payload.setOverallRating((short) 5);
        }

        if (payload.getSkillRatings() == null) {
            payload.setSkillRatings(new LinkedHashMap<>());
        }
        for (String skill : List.of("VOCABULARY", "SPEAKING", "PRONUNCIATION", "READING", "LISTENING", "GRAMMAR")) {
            int rating = payload.getSkillRatings().getOrDefault(skill, (int) payload.getOverallRating());
            payload.getSkillRatings().put(skill, Math.max(1, Math.min(5, rating)));
        }
    }

    private AiDraftReviewPayload buildRuleBasedDraft(
            String studentName, String periodDesc,
            int total, int submitted, int late, int missing,
            Double avgScore, int activeDays, Map<String, Object> stats) {

        int rating = 4;
        if (avgScore != null) {
            if (avgScore >= 85 && missing == 0) rating = 5;
            else if (avgScore >= 70 && missing <= 1) rating = 4;
            else if (avgScore >= 50) rating = 3;
            else rating = 2;
        } else if (total > 0 && submitted == 0) {
            rating = 2;
        }

        Map<String, Integer> skillRatings = new LinkedHashMap<>();
        Object skillAvgObj = stats.get("skillAverages");
        Map<String, Object> skillAverages = (skillAvgObj instanceof Map<?, ?> m) ? (Map<String, Object>) m : Collections.emptyMap();

        for (String skill : List.of("VOCABULARY", "SPEAKING", "PRONUNCIATION", "READING", "LISTENING", "GRAMMAR")) {
            Double skillScore = getDouble(skillAverages, skill);
            int skillR = rating;
            if (skillScore != null) {
                if (skillScore >= 85) skillR = 5;
                else if (skillScore >= 70) skillR = 4;
                else if (skillScore >= 50) skillR = 3;
                else skillR = 2;
            }
            skillRatings.put(skill, skillR);
        }

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Chào %s, giáo viên gửi em nhận xét đánh giá trong %s:\n\n", studentName, periodDesc));

        if (total > 0 && submitted >= total) {
            sb.append(String.format("- Tiến độ: Rất đáng khen khi em đã hoàn thành đầy đủ %d/%d bài tập của kỳ.", submitted, total));
            if (late > 0) {
                sb.append(String.format(" Tuy nhiên có %d bài còn nộp hơi sát hoặc muộn so với lịch học hàng ngày, em cố gắng sắp xếp thời gian đều hơn nhé.\n", late));
            } else {
                sb.append(" Tinh thần tự giác và đúng hạn rất tốt, hãy tiếp tục duy trì phong độ này!\n");
            }
        } else if (submitted > 0) {
            sb.append(String.format("- Tiến độ: Em đã hoàn thành %d/%d bài tập. Vẫn còn %d bài chưa nộp, em cần chú ý bám sát lộ trình để không bị dồn kiến thức.\n", submitted, total, missing));
        } else {
            sb.append(String.format("- Tiến độ: Trong kỳ này em chưa hoàn thành các bài tập được giao (%d bài). Hãy liên hệ với giáo viên nếu gặp khó khăn nhé.\n", total));
        }

        if (avgScore != null) {
            sb.append(String.format("- Kết quả: Điểm trung bình đạt %.1f/100. ", avgScore));
            if (avgScore >= 80) {
                sb.append("Khả năng tiếp thu bài rất nhanh và nắm vững các điểm ngữ pháp cũng như từ vựng trọng tâm.\n");
            } else if (avgScore >= 60) {
                sb.append("Em đã nắm được kiến thức nền tảng, nhưng cần rèn luyện thêm độ chính xác khi phát âm và làm bài tập kỹ năng.\n");
            } else {
                sb.append("Cần dành thêm thời gian ôn lại các từ vựng đã học và nghe lại bài giảng để cải thiện điểm số.\n");
            }
        }

        sb.append("- Kế hoạch tiếp theo: Hãy tiếp tục duy trì ít nhất 15-20 phút học mỗi ngày và tích cực tham gia các buổi luyện nói để tự tin hơn nhé. Chúc em học tốt!");

        return AiDraftReviewPayload.builder()
                .overallRating((short) rating)
                .skillRatings(skillRatings)
                .commentText(sb.toString())
                .build();
    }

    private String cleanJsonString(String raw) {
        String trimmed = raw.trim();
        if (trimmed.startsWith("```json")) {
            trimmed = trimmed.substring(7);
        } else if (trimmed.startsWith("```")) {
            trimmed = trimmed.substring(3);
        }
        if (trimmed.endsWith("```")) {
            trimmed = trimmed.substring(0, trimmed.length() - 3);
        }
        return trimmed.trim();
    }

    private int getInt(Map<String, Object> map, String key, int def) {
        Object v = map.get(key);
        if (v instanceof Number n) return n.intValue();
        return def;
    }

    private Double getDouble(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v instanceof Number n) return n.doubleValue();
        return null;
    }
}
