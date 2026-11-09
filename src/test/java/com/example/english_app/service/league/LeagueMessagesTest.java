package com.example.english_app.service.league;

import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.service.league.LeagueMessages.Message;
import com.example.english_app.service.league.LeagueSettlement.Result;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("LeagueMessages Unit Tests")
class LeagueMessagesTest {

    private final LeagueMessages messages = new LeagueMessages();

    @Test
    @DisplayName("Lên hạng nêu giải mới bằng tiếng Việt")
    void promotedVietnamese() {
        Message message = messages.result(LeagueTier.SILVER, Result.PROMOTED, 3, 420, "vi");

        assertEquals("Bạn lên giải Vàng! 🏆", message.title());
        assertTrue(message.body().contains("thứ 3"));
        assertTrue(message.body().contains("420 XP"));
        assertTrue(message.body().contains("giải Bạc"));
    }

    @Test
    @DisplayName("Xuống hạng nêu giải mới và khuyến khích quay lại")
    void demotedVietnamese() {
        Message message = messages.result(LeagueTier.GOLD, Result.DEMOTED, 29, 12, "vi");

        assertEquals("Bạn xuống giải Bạc", message.title());
        assertTrue(message.body().contains("quay lại giải Vàng"));
    }

    @Test
    @DisplayName("Giữ hạng")
    void stay() {
        Message message = messages.result(LeagueTier.BRONZE, Result.STAY, 14, 90, "vi");

        assertEquals("Kết quả giải đấu tuần qua", message.title());
        assertTrue(message.body().contains("giải Đồng"));
    }

    @Test
    @DisplayName("Locale en dùng tiếng Anh; locale lạ hoặc null dùng tiếng Việt")
    void localeSelection() {
        assertEquals("You moved up to Sapphire 🏆", messages.result(LeagueTier.GOLD, Result.PROMOTED, 1, 500, "en-US").title());
        assertEquals("Bạn xuống giải Đồng", messages.result(LeagueTier.SILVER, Result.DEMOTED, 30, 0, "fr").title());
        assertEquals("Bạn xuống giải Đồng", messages.result(LeagueTier.SILVER, Result.DEMOTED, 30, 0, null).title());
    }
}
