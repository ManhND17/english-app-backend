package com.example.english_app.dto.request;

import com.example.english_app.entity.enums.Role;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserUpdateRequest {
    @Size(max = 150, message = "Họ tên không được vượt quá 150 ký tự")
    @Pattern(regexp = "^$|.*\\S.*", message = "Họ tên không được để trống")
    private String fullName;

    // Blank clears the number; null leaves it unchanged.
    @Pattern(
            regexp = "^$|^(0|\\+84)[35789][0-9]{8}$",
            message = "Số điện thoại không hợp lệ"
    )
    private String phone;

    private String avatarUrl;
    private Role role;
    private Boolean isActive;
}
