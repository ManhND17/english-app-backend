package com.example.english_app.service.leaderboard;

import com.example.english_app.entity.enums.LeaderboardMetric;
import com.example.english_app.service.leaderboard.LeaderboardNotificationComposer.Kind;
import com.example.english_app.service.leaderboard.LeaderboardNotificationComposer.Message;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("LeaderboardNotificationComposer Unit Tests")
class LeaderboardNotificationComposerTest {

    private final LeaderboardNotificationComposer composer = new LeaderboardNotificationComposer();

    private static LeaderboardStanding standing(int rank, int total, long score, Integer previousRank, Long gap, Integer nextRank) {
        return new LeaderboardStanding(1L, rank, total, score, previousRank, gap, nextRank);
    }

    private Optional<Message> xp(LeaderboardStanding standing) {
        return composer.compose(standing, LeaderboardMetric.XP, null, "vi");
    }

    @Test
    @DisplayName("Không có điểm thì không gửi gì")
    void noScore_noMessage() {
        assertTrue(xp(standing(5, 20, 0, 2, 5L, 4)).isEmpty());
    }

    @Test
    @DisplayName("Tụt từ 3 hạng trở lên được ưu tiên hơn mọi tình huống khác, kể cả đang trên bục")
    void dropped_winsOverEverything() {
        Message message = xp(standing(4, 20, 500, 1, 5L, 3)).orElseThrow();

        assertEquals(Kind.DROPPED, message.kind());
        assertTrue(message.body().startsWith("Bạn tụt 3 hạng"));
    }

    @Test
    @DisplayName("Tụt dưới 3 hạng không phải là tin đáng báo")
    void smallDrop_isNotDropped() {
        Message message = xp(standing(3, 20, 500, 2, null, null)).orElseThrow();

        assertEquals(Kind.PODIUM, message.kind());
    }

    @Test
    @DisplayName("Lên từ 3 hạng trở lên")
    void climbed() {
        Message message = xp(standing(8, 30, 200, 12, 500L, 7)).orElseThrow();

        assertEquals(Kind.CLIMBED, message.kind());
        assertTrue(message.body().contains("4 hạng"));
    }

    @Test
    @DisplayName("Gần vượt: khoảng cách nhỏ hơn 20% điểm hoặc tối thiểu 10, nêu rõ hạng mục tiêu")
    void nearPass() {
        Message message = xp(standing(12, 50, 100, null, 18L, 11)).orElseThrow();

        assertEquals(Kind.NEAR_PASS, message.kind());
        assertEquals("Còn 18 XP nữa là bạn lên hạng 11 tuần này.", message.body());
    }

    @Test
    @DisplayName("Khoảng cách vượt ngưỡng thì không gọi là gần vượt")
    void farFromNext_isNotNearPass() {
        assertTrue(xp(standing(12, 50, 100, null, 21L, 11)).isEmpty());
    }

    @Test
    @DisplayName("Ngưỡng tối thiểu 10 áp dụng cho người điểm thấp")
    void nearPass_minimumGapApplies() {
        assertEquals(Kind.NEAR_PASS, xp(standing(30, 50, 20, null, 10L, 29)).orElseThrow().kind());
    }

    @Test
    @DisplayName("Bục vinh quang, top 10 và ngoài top 10")
    void podiumAndTopTen() {
        assertEquals(Kind.PODIUM, xp(standing(1, 40, 900, null, null, null)).orElseThrow().kind());
        assertEquals(Kind.TOP_TEN, xp(standing(7, 40, 300, null, 900L, 6)).orElseThrow().kind());
        assertTrue(xp(standing(25, 40, 100, null, 900L, 24)).isEmpty());
    }

    @Test
    @DisplayName("Top 10 chỉ có ý nghĩa khi có hơn 10 người tham gia")
    void topTen_needsMoreThanTenParticipants() {
        assertTrue(xp(standing(5, 8, 300, null, 900L, 4)).isEmpty());
    }

    @Test
    @DisplayName("Bảng xếp hạng khóa học nêu tên khóa; locale en dùng tiếng Anh; metric thời gian dùng đơn vị phút")
    void courseScopeLocaleAndUnit() {
        Message vi = composer.compose(standing(12, 50, 100, null, 18L, 11), LeaderboardMetric.STUDY_TIME, "IELTS B1", "vi").orElseThrow();
        Message en = composer.compose(standing(12, 50, 100, null, 18L, 11), LeaderboardMetric.XP, "IELTS B1", "en-US").orElseThrow();

        assertEquals("Còn 18 phút nữa là bạn lên hạng 11 trong khóa \"IELTS B1\".", vi.body());
        assertEquals("Only 18 XP to reach rank 11 in \"IELTS B1\".", en.body());
    }

    @Test
    @DisplayName("Locale lạ hoặc null được gửi bằng tiếng Việt")
    void unknownLocaleFallsBackToVietnamese() {
        Message message = composer.compose(standing(1, 40, 900, null, null, null), LeaderboardMetric.XP, null, null).orElseThrow();

        assertEquals("Bạn đang trên bục vinh quang 🏆", message.title());
    }
}
