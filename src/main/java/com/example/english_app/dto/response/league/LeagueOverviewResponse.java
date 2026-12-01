package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;
import com.example.english_app.service.systemsetting.config.LeagueConfig;

import java.time.LocalDate;
import java.util.List;

/** {@code activeRules} are the rules this week runs under; {@code null} until the week's rules are fixed (the league is off or the daily job has not run). */
public record LeagueOverviewResponse(boolean enabled, LocalDate weekStart, LocalDate weekEnd, int totalMembers,
                                     List<TierStat> tiers, LeagueConfig activeRules) {

    public record TierStat(LeagueTier tier, int cohorts, int members) {
    }
}
