package com.example.english_app.dto.request.subscription;

import com.example.english_app.entity.enums.PlanName;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * An admin grants a paid plan by hand (gift, compensation, payment received outside the app).
 *
 * @param durationDays omitted = the plan's own duration
 */
public record GrantSubscriptionRequest(
        @NotNull(message = "Vui lòng chọn học viên") Long userId,
        @NotNull(message = "Vui lòng chọn gói") PlanName plan,
        @Min(value = 1, message = "Thời hạn tối thiểu 1 ngày")
        @Max(value = 3650, message = "Thời hạn tối đa 3650 ngày") Integer durationDays) {
}
