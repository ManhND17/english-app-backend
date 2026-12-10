package com.example.english_app.dto.response.league;

import com.example.english_app.entity.enums.LeagueTier;

public record LeagueStudentHit(Long userId, String fullName, String email, String avatarUrl, LeagueTier tier,
                               Long cohortId, Integer cohortNumber) {
}
