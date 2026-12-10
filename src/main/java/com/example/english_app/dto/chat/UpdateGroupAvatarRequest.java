package com.example.english_app.dto.chat;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateGroupAvatarRequest {

    /** URL returned by {@code POST /upload-image}; null or blank removes the avatar. */
    @Size(max = 1000, message = "Đường dẫn ảnh nhóm tối đa 1000 ký tự")
    private String avatarUrl;
}
