package com.example.english_app.dto.response.limit;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.PlanName;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "data của lỗi hết lượt theo gói (6001, 8116, 8117, 9407, 9451, 9513)")
public record LimitDetails(
        LimitType limitType,
        @Schema(description = "Gói hiện tại của người dùng; null khi giới hạn không theo gói")
        PlanName currentPlan,
        @Schema(description = "Giới hạn; null khi không phải giới hạn đếm được")
        Integer limit,
        Integer used,
        @Schema(description = "Lúc lượt được làm mới (giờ Việt Nam); null khi không tự làm mới", example = "2026-11-27T00:00:00")
        LocalDateTime resetAt,
        @Schema(description = "Gói thấp nhất gỡ được giới hạn này; null khi nâng gói không giúp được")
        PlanName upgradeTo) {

    /** A daily counter: reached, renewed at the next midnight. */
    public static LimitDetails daily(LimitType type, PlanName currentPlan, int limit, PlanName upgradeTo) {
        return new LimitDetails(type, currentPlan, limit, limit, startOfTomorrow(), upgradeTo);
    }

    public static LocalDateTime startOfTomorrow() {
        return AppTimeZone.now().toLocalDate().plusDays(1).atStartOfDay();
    }
}
