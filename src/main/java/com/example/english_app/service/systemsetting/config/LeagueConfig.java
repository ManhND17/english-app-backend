package com.example.english_app.service.systemsetting.config;

import com.example.english_app.config.LeagueProperties;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Rules of the weekly league. A saved change applies from the next week, never to the week in progress. */
public record LeagueConfig(
        @NotNull(message = "Số người mỗi nhóm không được để trống")
        @Min(value = 5, message = "Số người mỗi nhóm phải từ 5 đến 100") @Max(value = 100, message = "Số người mỗi nhóm phải từ 5 đến 100")
        Integer cohortSize,
        @NotNull(message = "Số người lên hạng không được để trống")
        @Min(value = 1, message = "Số người lên hạng phải từ 1 đến 50") @Max(value = 50, message = "Số người lên hạng phải từ 1 đến 50")
        Integer promoteCount,
        @NotNull(message = "Số người xuống hạng không được để trống")
        @Min(value = 0, message = "Số người xuống hạng phải từ 0 đến 50") @Max(value = 50, message = "Số người xuống hạng phải từ 0 đến 50")
        Integer demoteCount,
        @NotNull(message = "XP tối thiểu để lên hạng không được để trống")
        @Min(value = 0, message = "XP tối thiểu để lên hạng phải từ 0 đến 10000") @Max(value = 10000, message = "XP tối thiểu để lên hạng phải từ 0 đến 10000")
        Integer minXpToPromote
) implements SettingValue {

    public static final LeagueConfig DEFAULT = new LeagueConfig(30, 10, 5, 10);

    /** The deployment's own defaults ({@code league.*} properties), used until an admin saves something. */
    public static LeagueConfig from(LeagueProperties properties) {
        return new LeagueConfig(properties.getCohortSize(), properties.getPromoteCount(), properties.getDemoteCount(),
                properties.getMinXpToPromote());
    }

    @JsonIgnore
    @AssertTrue(message = "Số người lên hạng cộng số người xuống hạng phải nhỏ hơn số người mỗi nhóm")
    public boolean isMovesFitInCohort() {
        if (cohortSize == null || promoteCount == null || demoteCount == null) {
            return true;
        }
        return promoteCount + demoteCount < cohortSize;
    }
}
