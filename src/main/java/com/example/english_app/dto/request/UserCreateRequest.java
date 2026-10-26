package com.example.english_app.dto.request;

import com.example.english_app.entity.enums.Role;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserCreateRequest {
    @NotBlank(message = "Email không được để trống")
    @Size(max = 100, message = "Email không được vượt quá 100 ký tự")
    @Pattern(
            regexp = "^\\s*[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}\\s*$",
            message = "Định dạng email không hợp lệ"
    )
    private String email;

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
    private String password;

    @NotBlank(message = "Họ và tên không được để trống")
    @Size(min = 2, max = 150, message = "Họ tên từ 2-150 ký tự")
    private String fullName;

    @Pattern(
            regexp = "^(0|\\+84)[3|5|7|8|9][0-9]{8}$",
            message = "Số điện thoại không hợp lệ"
    )
    private String phone;

    @NotNull(message = "Role không được để trống")
    private Role role;
}
