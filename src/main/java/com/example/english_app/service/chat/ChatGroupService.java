package com.example.english_app.service.chat;

import com.example.english_app.dto.chat.ChatConversationResponse;
import com.example.english_app.dto.chat.CreateGroupRequest;
import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.chat.ChatConversationMember;
import com.example.english_app.entity.chat.ChatMessage;
import com.example.english_app.entity.enums.ChatConversationType;
import com.example.english_app.entity.enums.ChatMemberRole;
import com.example.english_app.entity.enums.ChatMessageKind;
import com.example.english_app.entity.user.User;
import com.example.english_app.event.chat.ChatConversationChangedEvent;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.chat.ChatConversationMemberRepository;
import com.example.english_app.repository.chat.ChatConversationRepository;
import com.example.english_app.repository.chat.ChatMessageRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.storage.StoredFileStore;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Group chats: created by a teacher or admin, who becomes the group's ADMIN. Members are added only if the
 * person adding them may chat with them one-to-one. Every change leaves a SYSTEM note in the thread.
 */
@Service
@RequiredArgsConstructor
public class ChatGroupService {

    static final int MIN_OTHER_MEMBERS = 2;
    static final int MAX_MEMBERS = 100;

    private final ChatConversationRepository conversationRepository;
    private final ChatConversationMemberRepository memberRepository;
    private final ChatMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final ChatAccessService chatAccessService;
    private final ChatResponseAssembler assembler;
    private final ApplicationEventPublisher eventPublisher;
    private final StoredFileStore storedFileStore;

    @Transactional
    public ChatConversationResponse createGroup(Long creatorId, CreateGroupRequest request) {
        User creator = userRepository.findById(creatorId).orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        if (!chatAccessService.canCreateGroup(creator)) {
            throw ErrorCode.CHAT_GROUP_CREATE_FORBIDDEN.toException();
        }
        String name = request.getName() != null ? request.getName().trim() : "";
        if (name.isEmpty()) {
            throw new AppException(ErrorCode.CHAT_GROUP_INVALID, "Tên nhóm không được để trống");
        }

        List<User> others = loadAddableUsers(creatorId, request.getMemberIds());
        if (others.size() < MIN_OTHER_MEMBERS) {
            throw new AppException(ErrorCode.CHAT_GROUP_INVALID, "Nhóm cần ít nhất 3 người (bạn và 2 thành viên)");
        }
        if (others.size() + 1 > MAX_MEMBERS) {
            throw new AppException(ErrorCode.CHAT_GROUP_INVALID, "Nhóm tối đa " + MAX_MEMBERS + " thành viên");
        }

        ChatConversation group = conversationRepository.save(ChatConversation.builder()
                .type(ChatConversationType.GROUP)
                .name(name)
                .createdBy(creator)
                .build());

        memberRepository.save(newMember(group, creator, ChatMemberRole.ADMIN, 0L));
        others.forEach(user -> memberRepository.save(newMember(group, user, ChatMemberRole.MEMBER, 0L)));

        postSystemMessage(group, creator, creator.getFullName() + " đã tạo nhóm “" + name + "”");
        publishChanged(group.getId(), memberRepository.findUserIdsByConversationId(group.getId()));

        return assembler.toConversationResponse(group, creatorId);
    }

    @Transactional
    public ChatConversationResponse renameGroup(Long actorId, Long conversationId, String newName) {
        ChatConversation group = requireGroup(conversationId);
        ChatConversationMember actor = requireAdmin(conversationId, actorId);

        String name = newName != null ? newName.trim() : "";
        if (name.isEmpty()) {
            throw new AppException(ErrorCode.CHAT_GROUP_INVALID, "Tên nhóm không được để trống");
        }
        if (!name.equals(group.getName())) {
            group.setName(name);
            conversationRepository.save(group);
            postSystemMessage(group, actor.getUser(), actor.getUser().getFullName() + " đã đổi tên nhóm thành “" + name + "”");
            publishChanged(conversationId, memberRepository.findUserIdsByConversationId(conversationId));
        }
        return assembler.toConversationResponse(group, actorId);
    }

    @Transactional
    public ChatConversationResponse updateAvatar(Long actorId, Long conversationId, String avatarUrl) {
        ChatConversation group = requireGroup(conversationId);
        ChatConversationMember actor = requireAdmin(conversationId, actorId);

        String next = avatarUrl == null || avatarUrl.isBlank() ? null : avatarUrl.trim();
        String previous = group.getAvatarUrl();
        if (Objects.equals(next, previous)) {
            return assembler.toConversationResponse(group, actorId);
        }
        // Only an image the admin uploaded through our storage, so a group cannot point at an outside URL.
        if (next != null && !storedFileStore.isOwnedActiveImage(next, actorId)) {
            throw new AppException(ErrorCode.CHAT_GROUP_INVALID, "Ảnh nhóm không hợp lệ, vui lòng tải ảnh lên lại");
        }

        group.setAvatarUrl(next);
        conversationRepository.save(group);
        if (previous != null) {
            storedFileStore.queueDeletionByUrl(previous);
        }
        User user = actor.getUser();
        postSystemMessage(group, user, user.getFullName() + (next != null ? " đã đổi ảnh nhóm" : " đã xóa ảnh nhóm"));
        publishChanged(conversationId, memberRepository.findUserIdsByConversationId(conversationId));
        return assembler.toConversationResponse(group, actorId);
    }

    @Transactional
    public ChatConversationResponse addMembers(Long actorId, Long conversationId, List<Long> memberIds) {
        ChatConversation group = requireGroup(conversationId);
        ChatConversationMember actor = requireAdmin(conversationId, actorId);

        Set<Long> existing = new HashSet<>(memberRepository.findUserIdsByConversationId(conversationId));
        List<Long> newIds = memberIds == null ? List.of()
                : memberIds.stream().filter(Objects::nonNull).filter(id -> !existing.contains(id)).distinct().toList();
        List<User> users = loadAddableUsers(actorId, newIds);
        if (users.isEmpty()) {
            throw new AppException(ErrorCode.CHAT_GROUP_INVALID, "Không có thành viên mới để thêm");
        }
        if (existing.size() + users.size() > MAX_MEMBERS) {
            throw new AppException(ErrorCode.CHAT_GROUP_INVALID, "Nhóm tối đa " + MAX_MEMBERS + " thành viên");
        }

        // New members can read the history, but it does not count as unread for them.
        Long maxId = messageRepository.findMaxId(conversationId);
        long readFrom = maxId != null ? maxId : 0L;
        users.forEach(user -> memberRepository.save(newMember(group, user, ChatMemberRole.MEMBER, readFrom)));

        String names = String.join(", ", users.stream().map(User::getFullName).toList());
        postSystemMessage(group, actor.getUser(), actor.getUser().getFullName() + " đã thêm " + names + " vào nhóm");
        publishChanged(conversationId, memberRepository.findUserIdsByConversationId(conversationId));

        return assembler.toConversationResponse(group, actorId);
    }

    /** Removes a member (group admin only) or, when {@code targetUserId} is the actor, leaves the group. */
    @Transactional
    public void removeMember(Long actorId, Long conversationId, Long targetUserId) {
        ChatConversation group = requireGroup(conversationId);
        boolean leaving = actorId.equals(targetUserId);

        ChatConversationMember actor = memberRepository.findByConversationIdAndUserId(conversationId, actorId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);
        if (!leaving && actor.getRole() != ChatMemberRole.ADMIN) {
            throw ErrorCode.CHAT_GROUP_FORBIDDEN.toException();
        }
        ChatConversationMember target = leaving ? actor
                : memberRepository.findByConversationIdAndUserId(conversationId, targetUserId)
                        .orElseThrow(() -> new AppException(ErrorCode.CHAT_GROUP_INVALID, "Người này không còn trong nhóm"));

        List<Long> notify = new ArrayList<>(memberRepository.findUserIdsByConversationId(conversationId));
        User targetUser = target.getUser();
        boolean wasAdmin = target.getRole() == ChatMemberRole.ADMIN;
        memberRepository.delete(target);
        memberRepository.flush();

        List<ChatConversationMember> remaining = memberRepository.findWithUserByConversationId(conversationId);
        if (wasAdmin && remaining.stream().noneMatch(m -> m.getRole() == ChatMemberRole.ADMIN) && !remaining.isEmpty()) {
            // Hand the group over to its longest-standing member.
            ChatConversationMember heir = remaining.get(0);
            heir.setRole(ChatMemberRole.ADMIN);
            memberRepository.save(heir);
        }

        String note = leaving
                ? targetUser.getFullName() + " đã rời nhóm"
                : actor.getUser().getFullName() + " đã xóa " + targetUser.getFullName() + " khỏi nhóm";
        postSystemMessage(group, actor.getUser(), note);
        publishChanged(conversationId, notify);
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private ChatConversation requireGroup(Long conversationId) {
        ChatConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);
        if (!conversation.isGroup()) {
            throw ErrorCode.CHAT_NOT_A_GROUP.toException();
        }
        return conversation;
    }

    private ChatConversationMember requireAdmin(Long conversationId, Long userId) {
        ChatConversationMember member = memberRepository.findByConversationIdAndUserId(conversationId, userId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);
        if (member.getRole() != ChatMemberRole.ADMIN) {
            throw ErrorCode.CHAT_GROUP_FORBIDDEN.toException();
        }
        return member;
    }

    /** Distinct users the actor may chat with one-to-one; anyone else makes the request invalid. */
    private List<User> loadAddableUsers(Long actorId, List<Long> requestedIds) {
        if (requestedIds == null) {
            return List.of();
        }
        List<Long> ids = requestedIds.stream()
                .filter(Objects::nonNull)
                .filter(id -> !id.equals(actorId))
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, User> byId = new HashMap<>();
        userRepository.findAllById(ids).forEach(u -> byId.put(u.getId(), u));

        List<User> users = new ArrayList<>();
        for (Long id : ids) {
            User user = byId.get(id);
            if (user == null || user.getDeletedAt() != null) {
                throw new AppException(ErrorCode.CHAT_GROUP_INVALID, "Có thành viên không tồn tại");
            }
            if (!chatAccessService.canChat(actorId, id)) {
                throw new AppException(ErrorCode.CHAT_GROUP_INVALID,
                        "Bạn không thể thêm " + user.getFullName() + " vào nhóm");
            }
            users.add(user);
        }
        return users;
    }

    private ChatConversationMember newMember(ChatConversation group, User user, ChatMemberRole role, long lastReadId) {
        return ChatConversationMember.builder()
                .conversation(group)
                .user(user)
                .role(role)
                .lastReadId(lastReadId)
                .build();
    }

    private void postSystemMessage(ChatConversation group, User actor, String text) {
        ChatMessage note = messageRepository.save(ChatMessage.builder()
                .conversation(group)
                .sender(actor)
                .clientMessageId(UUID.randomUUID())
                .content(text)
                .kind(ChatMessageKind.SYSTEM)
                .build());
        group.setLastMessage(note);
        group.setLastMessageAt(LocalDateTime.now());
        conversationRepository.save(group);
        // The actor has obviously seen their own note.
        memberRepository.findByConversationIdAndUserId(group.getId(), actor.getId()).ifPresent(m -> {
            m.setLastReadId(note.getId());
            memberRepository.save(m);
        });
    }

    private void publishChanged(Long conversationId, List<Long> userIds) {
        eventPublisher.publishEvent(ChatConversationChangedEvent.builder()
                .conversationId(conversationId)
                .userIds(List.copyOf(userIds))
                .build());
    }
}
