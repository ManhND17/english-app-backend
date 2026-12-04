package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

import java.util.List;

/** {@code currentWeek} is null until the student has XP this week. */
public record LeagueStudentDetail(Long userId, String fullName, String email, String avatarUrl, LeagueTier tier,
                                  LeagueIneligibleReason ineligibleReason, LeagueStudentWeek currentWeek,
                                  List<LeagueStudentHistoryEntry> history) {
}
