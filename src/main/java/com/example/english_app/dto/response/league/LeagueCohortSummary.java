package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

public record LeagueCohortSummary(long id, int number, LeagueTier tier, boolean settled, int members, long totalXp,
                                  long topXp, int promoted, int demoted) {
}
