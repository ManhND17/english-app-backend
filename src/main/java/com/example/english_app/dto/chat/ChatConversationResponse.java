package com.example.english_app.dto.chat;

import com.example.english_app.entity.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatConversationResponse {

    private Long id;
    private Long counterpartId;
    private String counterpartName;
    private String counterpartEmail;
    private String counterpartAvatar;
    private Role counterpartRole;
    private Long lastMessageId;
    private String lastMessageContent;
    private LocalDateTime lastMessageAt;
    private long unreadCount;
    private boolean canSend;
}

