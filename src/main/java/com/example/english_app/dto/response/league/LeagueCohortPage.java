package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

import java.time.LocalDate;
import java.util.List;

public record LeagueCohortPage(LocalDate weekStart, LeagueTier tier, int page, int size, long total,
                               List<LeagueCohortSummary> cohorts) {
}
