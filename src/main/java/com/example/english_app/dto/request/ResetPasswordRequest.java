package com.example.english_app.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Last step of forgot password: {@code token} is the resetToken from POST /auth/verify-reset-otp.
 * Sent in the body, never the query string: a password in the URL ends up in access logs.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResetPasswordRequest {
    @NotBlank(message = "Phiên đặt lại mật khẩu không hợp lệ")
    private String token;

    /** Same rule as sign-up ({@link RegisterRequest#getPassword()}). */
    @NotBlank(message = "Mật khẩu mới không được để trống")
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
