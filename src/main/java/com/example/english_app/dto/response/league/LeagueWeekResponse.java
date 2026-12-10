package com.example.english_app.dto.response.league;

import java.time.LocalDate;

public record LeagueWeekResponse(LocalDate weekStart, LocalDate weekEnd, boolean current, boolean settled, int members) {
}
