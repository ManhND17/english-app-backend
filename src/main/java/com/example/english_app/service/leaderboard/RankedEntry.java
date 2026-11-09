package com.example.english_app.service.leaderboard;

/** A row of an ordered ranking; entries sharing a score share a rank. */
public record RankedEntry(Long userId, int rank, long score) {
}
