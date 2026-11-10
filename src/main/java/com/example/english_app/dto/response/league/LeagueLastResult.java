package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

import java.time.LocalDate;

/** How the previous settled week ended; outcome is PROMOTED, DEMOTED or STAY. */
public record LeagueLastResult(LocalDate weekStart, LeagueTier tier, int rank, long xp, String outcome) {
}
