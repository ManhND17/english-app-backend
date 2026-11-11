package com.example.english_app.dto.request.systemsetting;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateSystemSettingRequest {

    @NotNull(message = "Phiên bản cấu hình không được để trống")
    @Min(value = 0, message = "Phiên bản cấu hình không hợp lệ")
    private Integer version;

    @NotNull(message = "Giá trị cấu hình không được để trống")
    private JsonNode value;
}
