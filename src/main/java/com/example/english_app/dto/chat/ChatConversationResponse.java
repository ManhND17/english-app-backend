package com.example.english_app.dto.chat;

import com.example.english_app.entity.enums.ChatConversationType;
import com.example.english_app.entity.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatConversationResponse {

    private Long id;
    private ChatConversationType type;
    /** Display name: the group name, or the counterpart's name for a direct chat. */
    private String name;
    private String avatarUrl;
    private int memberCount;
    private Long createdById;

    /** Direct chats only: the other participant. Null for groups. */
    private Long counterpartId;
    private String counterpartName;
    private String counterpartEmail;
    private String counterpartAvatar;
    private Role counterpartRole;

    private Long lastMessageId;
    private Long lastMessageSenderId;
    private String lastMessageContent;
    private LocalDateTime lastMessageAt;
    private long unreadCount;
    private boolean canSend;

    /** The current user's read pointer and every member's, for "seen" indicators. */
    private Long myLastReadId;
    /** Messages up to this id were deleted from the current user's view ("Xóa đoạn chat"); 0 if never. */
    private Long myClearedBeforeId;
    private List<ChatMemberResponse> members;
}
