package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

import java.time.LocalDate;
import java.util.List;

public record LeagueOverviewResponse(LocalDate weekStart, LocalDate weekEnd, int totalMembers, List<TierStat> tiers) {

    public record TierStat(LeagueTier tier, int cohorts, int members) {
    }
}
