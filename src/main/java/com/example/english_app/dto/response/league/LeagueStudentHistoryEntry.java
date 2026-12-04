package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

import java.time.LocalDate;

public record LeagueStudentHistoryEntry(LocalDate weekStart, LeagueTier tier, long cohortId, int cohortNumber,
                                        int rank, long xp, String outcome) {
}
