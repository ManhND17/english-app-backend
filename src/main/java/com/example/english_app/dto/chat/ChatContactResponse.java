package com.example.english_app.dto.chat;

import com.example.english_app.entity.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatContactResponse {

    private Long counterpartId;
    private String fullName;
    private String email;
    private String avatarUrl;
    private Role role;
    private List<String> courseNames;
    private boolean canChat;
    private String cannotChatReason;
    private Long conversationId;
}

