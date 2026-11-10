package com.example.english_app.service.leaderboard;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("LeaderboardStandings Unit Tests")
class LeaderboardStandingsTest {

    @Test
    @DisplayName("Khoảng cách tính tới người có điểm cao hơn gần nhất, bỏ qua người bằng điểm")
    void gapSkipsTiedEntries() {
        List<LeaderboardStanding> standings = LeaderboardStandings.from(List.of(
                new RankedEntry(1L, 1, 100),
                new RankedEntry(2L, 2, 60),
                new RankedEntry(3L, 2, 60),
                new RankedEntry(4L, 4, 10)), Map.of());

        assertNull(standings.get(0).gapToNext());
        assertEquals(40L, standings.get(1).gapToNext());
        assertEquals(1, standings.get(1).nextRank());
        assertEquals(40L, standings.get(2).gapToNext());
        assertEquals(50L, standings.get(3).gapToNext());
        assertEquals(2, standings.get(3).nextRank());
        assertEquals(4, standings.get(3).total());
    }

    @Test
    @DisplayName("Mang theo hạng của lần chạy trước; người mới không có hạng cũ")
    void carriesPreviousRank() {
        List<LeaderboardStanding> standings = LeaderboardStandings.from(List.of(
                new RankedEntry(1L, 1, 100), new RankedEntry(2L, 2, 50)), Map.of(2L, 1));

        assertNull(standings.get(0).previousRank());
        assertEquals(1, standings.get(1).previousRank());
    }

    @Test
    @DisplayName("Danh sách rỗng")
    void empty() {
        assertTrue(LeaderboardStandings.from(List.of(), Map.of()).isEmpty());
    }
}
