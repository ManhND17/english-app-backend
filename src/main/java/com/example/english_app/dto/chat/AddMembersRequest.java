package com.example.english_app.dto.chat;

import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddMembersRequest {

    @NotEmpty(message = "Cần chọn ít nhất 1 thành viên")
    private List<Long> memberIds;
}
