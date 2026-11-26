package com.example.english_app.dto.response.tutor;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** AI tutor usage for the admin dashboard (design §5.4). */
public record TutorUsageResponse(
        LocalDate from,
        LocalDate to,
        List<Day> days,
        List<RoleUsage> byRole,
        List<TopUser> topUsers,
        double failureRate,
        Map<String, Long> documents) {

    @Schema(name = "TutorUsageDay")
    public record Day(LocalDate date, long questions, long summaries, long inputTokens, long outputTokens,
            long failed) {
    }

    @Schema(name = "TutorUsageByRole")
    public record RoleUsage(String role, long questions, long inputTokens, long outputTokens) {
    }

    @Schema(name = "TutorUsageTopUser")
    public record TopUser(long userId, String fullName, String role, long questions, long inputTokens,
            long outputTokens) {
    }
}
