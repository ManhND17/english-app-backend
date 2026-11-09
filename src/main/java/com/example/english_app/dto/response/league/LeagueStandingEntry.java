package com.example.english_app.dto.response.league;

public record LeagueStandingEntry(int rank, Long userId, String displayName, String avatarUrl, long xp,
                                  LeagueZone zone, boolean currentViewer) {
}
