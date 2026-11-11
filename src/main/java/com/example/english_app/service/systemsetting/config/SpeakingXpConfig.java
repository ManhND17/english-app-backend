package com.example.english_app.service.systemsetting.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * XP of a completed speaking session: {@code baseXp} plus {@code maxHintBonus} reduced by {@code penaltyPerHint}
 * for every hint used (never below 0). Learner-created scenarios earn the flat {@code customScenarioXp}.
 */
public record SpeakingXpConfig(
        @NotNull(message = "XP cơ bản không được để trống")
        @Min(value = 0, message = "XP cơ bản phải từ 0 đến 200") @Max(value = 200, message = "XP cơ bản phải từ 0 đến 200")
        Integer baseXp,
        @NotNull(message = "XP thưởng tối đa không được để trống")
        @Min(value = 0, message = "XP thưởng tối đa phải từ 0 đến 100") @Max(value = 100, message = "XP thưởng tối đa phải từ 0 đến 100")
        Integer maxHintBonus,
        @NotNull(message = "XP trừ mỗi gợi ý không được để trống")
        @Min(value = 0, message = "XP trừ mỗi gợi ý phải từ 0 đến 50") @Max(value = 50, message = "XP trừ mỗi gợi ý phải từ 0 đến 50")
        Integer penaltyPerHint,
        @NotNull(message = "XP tình huống tự tạo không được để trống")
        @Min(value = 0, message = "XP tình huống tự tạo phải từ 0 đến 200") @Max(value = 200, message = "XP tình huống tự tạo phải từ 0 đến 200")
        Integer customScenarioXp
) implements SettingValue {

    public static final SpeakingXpConfig DEFAULT = new SpeakingXpConfig(20, 10, 2, 10);

    public short xpFor(boolean customScenario, int hintsUsed) {
        if (customScenario) {
            return customScenarioXp.shortValue();
        }
        return (short) (baseXp + Math.max(0, maxHintBonus - hintsUsed * penaltyPerHint));
    }
}
