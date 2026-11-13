package com.example.english_app.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class AdminResetPasswordRequest {
    @NotBlank(message = "Mật khẩu không được để trống")
    @Pattern(
            regexp = "^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])"
                    + "(?=.*[@#$%^&+=!])"
                    + "(?=\\S+$)"
                    + ".{8,72}$",
            message = "Mật khẩu phải từ 8-72 ký tự, không có khoảng trắng, "
                    + "bao gồm ít nhất 1 chữ hoa, 1 chữ thường, "
                    + "1 số và 1 ký tự đặc biệt"
    )
    private String newPassword;
}
