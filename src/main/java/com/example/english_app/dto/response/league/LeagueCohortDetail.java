package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

import java.time.LocalDate;
import java.util.List;

/** For a week in progress {@code zone} is a projection; once {@code settled} it is what happened. */
public record LeagueCohortDetail(long cohortId, int number, LocalDate weekStart, LocalDate weekEnd, LeagueTier tier,
                                 boolean settled, int rankedCount, int promoteSlots, int demoteSlots, int minXpToPromote,
                                 List<LeagueCohortMember> members) {
}
