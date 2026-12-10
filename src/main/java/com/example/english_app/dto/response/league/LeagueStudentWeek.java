package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

import java.time.LocalDate;

public record LeagueStudentWeek(LocalDate weekStart, long cohortId, int cohortNumber, LeagueTier tier, int size,
                                Integer rank, long xp, LeagueZone zone) {
}
