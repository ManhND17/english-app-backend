package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.subscription.SubscriptionPlan;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionPlanResponse {
    private Long id;
    private PlanName name;
    private BigDecimal price;
    private Integer durationDays;
    private Integer aiPromptLimit;
    private Integer customScenarioLimit;
    private Integer customSessionTurnLimit;
    /** AI tutor questions a day; null = unlimited. */
    private Integer tutorDailyLimit;
    @Schema(description = "Mô tả đã điền số giới hạn của gói: đây là chữ hiển thị cho người dùng")
    private String description;
    @Schema(description = "Mô tả gốc còn nguyên biến như {tutorDailyLimit:câu}; màn sửa gói của admin dùng trường này")
    private String descriptionTemplate;
    private String googleProductId;
    private String appleProductId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** @param description the template with the plan's limits filled in */
    public static SubscriptionPlanResponse fromEntity(SubscriptionPlan entity, String description) {
        if (entity == null) return null;
        return SubscriptionPlanResponse.builder()
                .id(entity.getId())
                .name(entity.getName())
                .price(entity.getPrice())
                .durationDays(entity.getDurationDays())
                .aiPromptLimit(entity.getAiPromptLimit())
                .customScenarioLimit(entity.getCustomScenarioLimit())
                .customSessionTurnLimit(entity.getCustomSessionTurnLimit())
                .tutorDailyLimit(entity.getTutorDailyLimit())
                .description(description)
                .descriptionTemplate(entity.getDescription())
                .googleProductId(entity.getGoogleProductId())
                .appleProductId(entity.getAppleProductId())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .build();
    }
}
