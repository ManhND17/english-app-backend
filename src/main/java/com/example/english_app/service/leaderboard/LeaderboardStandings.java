package com.example.english_app.service.leaderboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class LeaderboardStandings {

    private LeaderboardStandings() {
    }

    /**
     * @param ordered best first, as the ranking shows it
     * @param previousRanks rank per user at the previous run; empty when it is not comparable (new week, first run)
     */
    static List<LeaderboardStanding> from(List<RankedEntry> ordered, Map<Long, Integer> previousRanks) {
        List<LeaderboardStanding> standings = new ArrayList<>(ordered.size());
        Long betterScore = null;
        Integer betterRank = null;
        for (int i = 0; i < ordered.size(); i++) {
            RankedEntry entry = ordered.get(i);
            if (i > 0 && ordered.get(i - 1).score() > entry.score()) {
                betterScore = ordered.get(i - 1).score();
                betterRank = ordered.get(i - 1).rank();
            }
            standings.add(new LeaderboardStanding(
                    entry.userId(), entry.rank(), ordered.size(), entry.score(),
                    previousRanks.get(entry.userId()),
                    betterScore == null ? null : betterScore - entry.score(),
                    betterRank));
        }
        return standings;
    }
}
