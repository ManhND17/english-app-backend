package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.service.systemsetting.config.LeagueConfig;

import java.time.LocalDate;
import java.util.List;

/**
 * {@code activeRules} are the rules the week runs under; null until they are fixed (the league is off or the daily job
 * has not run). {@code promoted}, {@code demoted} and {@code kept} stay 0 until the week is settled.
 */
public record LeagueOverviewResponse(boolean enabled, LocalDate weekStart, LocalDate weekEnd, boolean settled,
                                     int totalMembers, List<TierStat> tiers, LeagueConfig activeRules) {

    public record TierStat(LeagueTier tier, int cohorts, int members, int promoted, int demoted, int kept) {
    }
}
