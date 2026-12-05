package com.example.english_app.dto.request;

import com.example.english_app.entity.enums.PlanName;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SubscriptionPlanRequest {
    @NotNull(message = "Plan name is required")
    private PlanName name;

    @NotNull(message = "Price is required")
    @Min(value = 0, message = "Price must be >= 0")
    private BigDecimal price;

    @NotNull(message = "Duration days is required")
    @Min(value = 1, message = "Duration must be at least 1 day")
    private Integer durationDays;

    private Integer aiPromptLimit;

    /** Learner-created speaking scenarios allowed; omitted on update = unchanged. */
    @Min(value = 1, message = "Custom scenario limit must be >= 1")
    private Integer customScenarioLimit;

    /** Learner turns per session of a learner-created scenario; omitted on update = unchanged. */
    @Min(value = 1, message = "Custom session turn limit must be >= 1")
    private Integer customSessionTurnLimit;

    /** AI tutor questions a day; omitted = unchanged, -1 = unlimited. */
    @Min(value = -1, message = "Giới hạn câu hỏi gia sư AI phải >= 0, hoặc -1 để không giới hạn")
    private Integer tutorDailyLimit;

    private String description;

    /** Google Play subscription product id; omitted = unchanged, blank = not sold on Google Play. */
    @Size(max = 100, message = "Google Play product id tối đa 100 ký tự")
    private String googleProductId;

    /** App Store product id; omitted = unchanged, blank = not sold on the App Store. */
    @Size(max = 100, message = "App Store product id tối đa 100 ký tự")
    private String appleProductId;
}
