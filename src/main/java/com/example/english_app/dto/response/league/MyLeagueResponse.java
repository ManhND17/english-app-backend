package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * {@code participating=false}: the student has no XP this week yet and will join a cohort with the first XP.
 * {@code hidden=true}: the student opted out of leaderboards, so leagues are off for them.
 */
public record MyLeagueResponse(boolean hidden, boolean participating, LeagueTier tier, LocalDate weekStart,
                               LocalDate weekEnd, LocalDateTime resetsAt, int cohortSize, Integer myRank, long myXp,
                               LeagueZone myZone, int promoteSlots, int demoteSlots, int minXpToPromote,
                               List<LeagueStandingEntry> standings, LeagueLastResult lastResult) {
}
