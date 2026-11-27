package com.example.english_app.dto.response.leaderboard;

public record AdminLeaderboardEntryResponse(int rank, Long userId, String fullName, String email, String avatarUrl,
                                            long score, boolean myStudent) {
}
