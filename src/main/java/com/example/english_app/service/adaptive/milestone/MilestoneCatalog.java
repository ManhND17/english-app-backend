package com.example.english_app.service.adaptive.milestone;

import com.example.english_app.service.notification.NotificationOutboxService;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class MilestoneCatalog {

    public static final List<Integer> STREAK_THRESHOLDS = List.of(7, 14, 30);
    public static final List<Integer> ACTIVITY_THRESHOLDS = List.of(10, 50, 100);
    public static final List<Integer> SKILL_THRESHOLDS = List.of(60, 80);

    public Optional<NotificationMessage> notification(MilestoneCandidate candidate) {
        return switch (candidate.type()) {
            case STREAK -> {
                int days = Integer.parseInt(candidate.key());
                yield Optional.of(new NotificationMessage(
                        100 + days,
                        "🔥 Chuỗi " + days + " ngày!",
                        "Bạn đã học liên tục " + days + " ngày. Giữ vững phong độ nhé!"));
            }
            case ROADMAP_WEEK -> {
                int week = candidate.payload().path("weekNumber").asInt();
                yield Optional.of(new NotificationMessage(
                        200,
                        "Hoàn thành chặng " + week,
                        "Bạn đã xong chặng " + week + " của lộ trình. Chặng tiếp theo đã mở."));
            }
            case ROADMAP -> Optional.of(new NotificationMessage(
                    300,
                    "🎉 Hoàn thành lộ trình! Làm bài kiểm tra cuối khóa để xem bạn tiến bộ thế nào",
                    "Bạn đã hoàn thành toàn bộ lộ trình hiện tại. Làm bài kiểm tra cuối khóa để nhận đánh giá và gợi ý lộ trình tiếp theo!",
                    NotificationOutboxService.target("FINAL_TEST")));
            default -> Optional.empty();
        };
    }

    public record NotificationMessage(int priority, String title, String body, JsonNode target) {
        public NotificationMessage(int priority, String title, String body) {
            this(priority, title, body, null);
        }
    }
}
