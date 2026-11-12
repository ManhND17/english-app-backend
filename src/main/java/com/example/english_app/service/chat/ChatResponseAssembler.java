package com.example.english_app.service.chat;

import com.example.english_app.dto.chat.ChatConversationResponse;
import com.example.english_app.dto.chat.ChatMemberResponse;
import com.example.english_app.dto.chat.ChatMessageResponse;
import com.example.english_app.dto.chat.ChatReplyPreview;
import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.chat.ChatConversationMember;
import com.example.english_app.entity.chat.ChatMessage;
import com.example.english_app.entity.enums.ChatMessageKind;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.chat.ChatConversationMemberRepository;
import com.example.english_app.repository.chat.ChatMessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Builds the chat DTOs shared by the direct-chat and group-chat services. */
@Component
@RequiredArgsConstructor
public class ChatResponseAssembler {

    private static final int REPLY_PREVIEW_MAX = 140;

    private final ChatConversationMemberRepository memberRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatAccessService chatAccessService;

    public ChatConversationResponse toConversationResponse(ChatConversation conv, Long currentUserId) {
        return toConversationResponse(conv, currentUserId, memberRepository.findWithUserByConversationId(conv.getId()));
    }

    public ChatConversationResponse toConversationResponse(ChatConversation conv, Long currentUserId,
                                                           List<ChatConversationMember> members) {
        ChatConversationMember me = members.stream()
                .filter(m -> m.getUser().getId().equals(currentUserId))
                .findFirst()
                .orElse(null);
        long myLastReadId = me != null ? me.getLastReadId() : 0L;
        long myClearedBeforeId = me != null ? me.getClearedBeforeId() : 0L;
        long unreadCount = messageRepository.countUnread(conv.getId(), Math.max(myLastReadId, myClearedBeforeId), currentUserId);

        ChatConversationResponse.ChatConversationResponseBuilder builder = ChatConversationResponse.builder()
                .id(conv.getId())
                .type(conv.getType())
                .memberCount(members.size())
                .createdById(conv.getCreatedBy() != null ? conv.getCreatedBy().getId() : null)
                .unreadCount(unreadCount)
                .myLastReadId(myLastReadId)
                .myClearedBeforeId(myClearedBeforeId)
                .members(members.stream().map(this::toMemberResponse).toList());

        if (conv.isGroup()) {
            builder.name(groupDisplayName(conv, members))
                    .avatarUrl(conv.getAvatarUrl())
                    .canSend(me != null && chatAccessService.canSendInGroup(me.getUser()));
        } else {
            User counterpart = members.stream()
                    .map(ChatConversationMember::getUser)
                    .filter(u -> !u.getId().equals(currentUserId))
                    .findFirst()
                    .orElseGet(() -> slotCounterpart(conv, currentUserId));
            boolean canSend = conv.getStudent() != null && conv.getTeacher() != null
                    && chatAccessService.canChat(conv.getStudent().getId(), conv.getTeacher().getId());
            builder.name(counterpart != null ? counterpart.getFullName() : null)
                    .avatarUrl(counterpart != null ? counterpart.getAvatarUrl() : null)
                    .counterpartId(counterpart != null ? counterpart.getId() : null)
                    .counterpartName(counterpart != null ? counterpart.getFullName() : null)
                    .counterpartEmail(counterpart != null ? counterpart.getEmail() : null)
                    .counterpartAvatar(counterpart != null ? counterpart.getAvatarUrl() : null)
                    .counterpartRole(counterpart != null ? counterpart.getRole() : null)
                    .canSend(canSend);
        }

        ChatMessage last = conv.getLastMessage();
        if (last != null && last.getId() > myClearedBeforeId) {
            builder.lastMessageId(last.getId())
                    .lastMessageSenderId(last.getSender() != null ? last.getSender().getId() : null)
                    .lastMessageContent(lastMessagePreview(last, conv.isGroup(), currentUserId))
                    .lastMessageAt(conv.getLastMessageAt());
        } else {
            builder.lastMessageAt(conv.getLastMessageAt());
        }

        return builder.build();
    }

    public ChatMessageResponse toMessageResponse(ChatMessage message, Long currentUserId) {
        boolean deleted = message.getDeletedAt() != null;
        return ChatMessageResponse.builder()
                .id(message.getId())
                .conversationId(message.getConversation().getId())
                .senderId(message.getSender().getId())
                .senderName(message.getSender().getFullName())
                .senderAvatar(message.getSender().getAvatarUrl())
                .clientMessageId(message.getClientMessageId())
                .content(deleted ? "" : message.getContent())
                .attachmentUrl(deleted ? null : message.getAttachmentUrl())
                .attachmentName(deleted ? null : message.getAttachmentName())
                .attachmentType(deleted ? null : message.getAttachmentType())
                .attachmentSize(deleted ? null : message.getAttachmentSize())
                .kind(message.getKind())
                .replyTo(deleted ? null : toReplyPreview(message.getReplyTo()))
                .editedAt(message.getEditedAt())
                .deleted(deleted)
                .createdAt(message.getCreatedAt())
                .isMine(message.getSender().getId().equals(currentUserId))
                .build();
    }

    public ChatMemberResponse toMemberResponse(ChatConversationMember member) {
        User user = member.getUser();
        return ChatMemberResponse.builder()
                .userId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .avatarUrl(user.getAvatarUrl())
                .role(user.getRole())
                .memberRole(member.getRole())
                .lastReadId(member.getLastReadId())
                .build();
    }

    private ChatReplyPreview toReplyPreview(ChatMessage replied) {
        if (replied == null) {
            return null;
        }
        boolean deleted = replied.getDeletedAt() != null;
        String content = deleted ? null : replied.getContent();
        if (content != null && content.length() > REPLY_PREVIEW_MAX) {
            content = content.substring(0, REPLY_PREVIEW_MAX - 1) + "…";
        }
        return ChatReplyPreview.builder()
                .id(replied.getId())
                .senderId(replied.getSender().getId())
                .senderName(replied.getSender().getFullName())
                .content(content)
                .attachmentType(deleted ? null : replied.getAttachmentType())
                .attachmentName(deleted ? null : replied.getAttachmentName())
                .deleted(deleted)
                .build();
    }

    private String lastMessagePreview(ChatMessage last, boolean group, Long currentUserId) {
        if (last.getDeletedAt() != null) {
            return ChatPreviewText.RECALLED;
        }
        if (last.getKind() == ChatMessageKind.SYSTEM) {
            return last.getContent();
        }
        String text = last.getContent();
        if ((text == null || text.isBlank()) && last.getAttachmentUrl() != null) {
            text = ChatPreviewText.forAttachment(last.getAttachmentType());
        }
        if (text == null) {
            return null;
        }
        User sender = last.getSender();
        if (sender != null && sender.getId().equals(currentUserId)) {
            return "Bạn: " + text;
        }
        if (group && sender != null) {
            return sender.getFullName() + ": " + text;
        }
        return text;
    }

    /** Group name, or the first members' names when the group was never named. */
    private String groupDisplayName(ChatConversation conv, List<ChatConversationMember> members) {
        if (conv.getName() != null && !conv.getName().isBlank()) {
            return conv.getName();
        }
        List<String> names = members.stream().limit(3).map(m -> m.getUser().getFullName()).toList();
        return String.join(", ", names);
    }

    private User slotCounterpart(ChatConversation conv, Long currentUserId) {
        if (conv.getStudent() != null && !conv.getStudent().getId().equals(currentUserId)) {
            return conv.getStudent();
        }
        return conv.getTeacher();
    }
}
