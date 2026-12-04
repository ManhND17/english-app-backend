package com.example.english_app.dto.response.league;

/** {@code rank}, {@code zone} and {@code outcome} are null for members who are not ranked (see {@code ineligibleReason}). */
public record LeagueCohortMember(Integer rank, Long userId, String fullName, String email, String avatarUrl, long xp,
                                 LeagueZone zone, String outcome, LeagueIneligibleReason ineligibleReason) {
}
