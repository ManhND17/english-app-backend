package com.example.english_app.dto.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import io.swagger.v3.oas.annotations.media.Schema;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OnboardingSettingsRequest {

    @NotNull(message = "Mục tiêu XP không được để trống")
    @Schema(description = "Mục tiêu XP hàng ngày. Chỉ chấp nhận các mức trong dailyGoalOptions của trạng thái onboarding (mặc định 10, 20, 30, 50)", example = "20")
    private Short dailyGoalXp;

    @Schema(type = "string", example = "20:30:00", description = "Thời gian nhắc nhở học hàng ngày (định dạng HH:mm:ss)")
    private LocalTime reminderTime;

}

