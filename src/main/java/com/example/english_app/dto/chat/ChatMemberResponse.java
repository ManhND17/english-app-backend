package com.example.english_app.dto.chat;

import com.example.english_app.entity.enums.ChatMemberRole;
import com.example.english_app.entity.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A conversation member as the client sees it; {@code lastReadId} drives the "seen" indicator. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMemberResponse {
    private Long userId;
    private String fullName;
    private String email;
    private String avatarUrl;
    /** System role of the user (STUDENT / TEACHER / ADMIN). */
    private Role role;
    /** Role inside this conversation (ADMIN may manage a group). */
    private ChatMemberRole memberRole;
    private Long lastReadId;
}
