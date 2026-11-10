package com.example.english_app.service.leaderboard;

/**
 * One student's place in a ranking, with what the daily notification needs to know about the neighbourhood.
 *
 * @param previousRank rank at the previous daily run, null when there is nothing comparable
 * @param gapToNext    score still needed to pass the nearest better student, null for first place
 * @param nextRank     rank of that student
 */
public record LeaderboardStanding(Long userId, int rank, int total, long score,
                                  Integer previousRank, Long gapToNext, Integer nextRank) {
}
