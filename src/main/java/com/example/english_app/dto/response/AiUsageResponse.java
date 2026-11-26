package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.PlanName;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AiUsageResponse {
    private PlanName plan;
    /** AI requests allowed per day; {@code null} = unlimited. */
    private Integer dailyLimit;
    private int usedToday;
    /** {@code null} = unlimited. */
    private Integer remainingToday;
    private long customScenarioCount;
    private int customScenarioLimit;
    /** Learner turns allowed in one session of a learner-created scenario. */
    private int customSessionTurnLimit;
    @Schema(description = "Lúc các lượt theo ngày được làm mới (0 giờ hôm sau, giờ Việt Nam)", example = "2026-11-27T00:00:00")
    private LocalDateTime resetAt;
    @Schema(description = "Lượt của từng loại giới hạn; feature trùng limitType trong data của lỗi hết lượt")
    private List<FeatureUsage> features;

    @Schema(name = "AiFeatureUsage")
    public record FeatureUsage(
            LimitType feature,
            @Schema(description = "null = không giới hạn") Integer limit,
            int used,
            @Schema(description = "null = không giới hạn") Integer remaining,
            @Schema(description = "null khi không tự làm mới theo ngày") LocalDateTime resetAt) {

        public static FeatureUsage of(LimitType feature, Integer limit, int used, LocalDateTime resetAt) {
            return new FeatureUsage(feature, limit, used, limit == null ? null : Math.max(0, limit - used), resetAt);
        }
    }
}
