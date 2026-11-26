package com.example.english_app.service.chat;

import com.example.english_app.dto.chat.*;
import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.chat.ChatConversationMember;
import com.example.english_app.entity.chat.ChatMessage;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.dto.response.limit.LimitDetails;
import com.example.english_app.dto.response.limit.RetryDetails;
import com.example.english_app.entity.enums.ChatConversationType;
import com.example.english_app.entity.enums.ChatMemberRole;
import com.example.english_app.entity.enums.ChatMessageKind;
import com.example.english_app.entity.enums.LimitType;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.event.chat.ChatConversationChangedEvent;
import com.example.english_app.event.chat.ChatMessageCreatedEvent;
import com.example.english_app.event.chat.ChatMessageUpdatedEvent;
import com.example.english_app.event.chat.ChatReadEvent;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.chat.ChatConversationMemberRepository;
import com.example.english_app.repository.chat.ChatConversationRepository;
import com.example.english_app.repository.chat.ChatMessageRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatService {

    private static final int SEARCH_MAX_RESULTS = 50;
    private static final int WINDOW_HALF_MAX = 50;

    private final ChatConversationRepository conversationRepository;
    private final ChatConversationMemberRepository memberRepository;
    private final ChatMessageRepository messageRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final UserRepository userRepository;
    private final ChatAccessService chatAccessService;
    private final ChatRateLimiterService rateLimiterService;
    private final ChatResponseAssembler assembler;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${chat.message-max-length:2000}")
    private int messageMaxLength;

    @Value("${chat.page-size-max:100}")
    private int pageSizeMax;

    @Value("${chat.attachment-url-prefix:https://res.cloudinary.com/}")
    private String attachmentUrlPrefix;

    // ── Contacts ────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ChatContactResponse> getContacts(Long currentUserId) {
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

        List<ChatContactResponse> contacts = new ArrayList<>();

        if (currentUser.getRole() == Role.STUDENT) {
            List<User> teachers = courseStudentRepository.findActiveTeachersOfStudent(currentUserId);
            for (User teacher : teachers) {
                List<Course> sharedCourses = courseStudentRepository.findSharedActiveCourses(currentUserId, teacher.getId());
                List<String> courseNames = sharedCourses.stream().map(Course::getName).toList();
                boolean canChat = chatAccessService.canChat(currentUserId, teacher.getId());
                String reason = chatAccessService.cannotChatReason(currentUserId, teacher.getId());

                Long conversationId = conversationRepository.findByStudentIdAndTeacherId(currentUserId, teacher.getId())
                        .map(ChatConversation::getId)
                        .orElse(null);

                contacts.add(ChatContactResponse.builder()
                        .counterpartId(teacher.getId())
                        .fullName(teacher.getFullName())
                        .email(teacher.getEmail())
                        .avatarUrl(teacher.getAvatarUrl())
                        .role(teacher.getRole())
                        .courseNames(courseNames)
                        .canChat(canChat)
                        .cannotChatReason(reason)
                        .conversationId(conversationId)
                        .build());
            }
            contacts.addAll(adminContacts(currentUserId));
        } else if (currentUser.getRole() == Role.TEACHER) {
            List<User> students = courseStudentRepository.findActiveStudentsOfTeacher(currentUserId);
            for (User student : students) {
                List<Course> sharedCourses = courseStudentRepository.findSharedActiveCourses(student.getId(), currentUserId);
                List<String> courseNames = sharedCourses.stream().map(Course::getName).toList();
                boolean canChat = chatAccessService.canChat(student.getId(), currentUserId);
                String reason = chatAccessService.cannotChatReason(student.getId(), currentUserId);

                Long conversationId = conversationRepository.findByStudentIdAndTeacherId(student.getId(), currentUserId)
                        .map(ChatConversation::getId)
                        .orElse(null);

                contacts.add(ChatContactResponse.builder()
                        .counterpartId(student.getId())
                        .fullName(student.getFullName())
                        .email(student.getEmail())
                        .avatarUrl(student.getAvatarUrl())
                        .role(student.getRole())
                        .courseNames(courseNames)
                        .canChat(canChat)
                        .cannotChatReason(reason)
                        .conversationId(conversationId)
                        .build());
            }
            contacts.addAll(adminContacts(currentUserId));
        } else if (currentUser.getRole() == Role.ADMIN) {
            // Admin may chat with every teacher and every student currently holding Pro Max.
            List<PlanName> proMaxPlans = PlanAccessService.plansCovering(PlanName.PRO_MAX);
            List<User> targets = new ArrayList<>();
            targets.addAll(userRepository.findActiveByRole(Role.TEACHER));
            targets.addAll(userRepository.findActiveStudentsWithPlan(proMaxPlans, LocalDateTime.now()));

            for (User target : targets) {
                boolean canChat = chatAccessService.canChat(currentUserId, target.getId());
                String reason = chatAccessService.cannotChatReason(currentUserId, target.getId());

                // Admin always occupies the teacher slot, the counterpart the student slot.
                Long conversationId = conversationRepository.findByStudentIdAndTeacherId(target.getId(), currentUserId)
                        .map(ChatConversation::getId)
                        .orElse(null);

                contacts.add(ChatContactResponse.builder()
                        .counterpartId(target.getId())
                        .fullName(target.getFullName())
                        .email(target.getEmail())
                        .avatarUrl(target.getAvatarUrl())
                        .role(target.getRole())
                        .courseNames(List.of())
                        .canChat(canChat)
                        .cannotChatReason(reason)
                        .conversationId(conversationId)
                        .build());
            }
        }

        return contacts;
    }

    @Transactional(readOnly = true)
    public ChatAccessResponse getAccess(Long currentUserId) {
        User user = userRepository.findById(currentUserId).orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        return chatAccessService.accessOf(user);
    }

    /** Every active admin, listed for teachers and students; a student without Pro Max sees them locked. */
    private List<ChatContactResponse> adminContacts(Long currentUserId) {
        List<ChatContactResponse> admins = new ArrayList<>();
        for (User admin : userRepository.findActiveByRole(Role.ADMIN)) {
            // An admin always takes the teacher slot of a direct conversation, the other person the student slot.
            Long conversationId = conversationRepository.findByStudentIdAndTeacherId(currentUserId, admin.getId())
                    .map(ChatConversation::getId)
                    .orElse(null);
            admins.add(ChatContactResponse.builder()
                    .counterpartId(admin.getId())
                    .fullName(admin.getFullName())
                    .email(admin.getEmail())
                    .avatarUrl(admin.getAvatarUrl())
                    .role(admin.getRole())
                    .courseNames(List.of())
                    .canChat(chatAccessService.canChat(currentUserId, admin.getId()))
                    .cannotChatReason(chatAccessService.cannotChatReason(currentUserId, admin.getId()))
                    .conversationId(conversationId)
                    .build());
        }
        return admins;
    }

    // ── Conversations ───────────────────────────────────────────────────────

    @Transactional
    public ChatConversationResponse getOrCreateConversation(Long currentUserId, Long counterpartId) {
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        User counterpart = userRepository.findById(counterpartId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

        if (!chatAccessService.canChat(currentUserId, counterpartId)) {
            String reason = chatAccessService.cannotChatReason(currentUserId, counterpartId);
            if (ChatAccessService.REASON_PLAN_REQUIRED.equals(reason)) {
                throw planRequired(currentUser);
            }
            throw ErrorCode.CHAT_NOT_ALLOWED.toException();
        }

        // The direct pair lives in two fixed slots so it stays unique: an ADMIN always takes the teacher
        // slot; otherwise the STUDENT takes the student slot and the TEACHER the teacher slot.
        final User student;
        final User teacher;
        if (currentUser.getRole() == Role.ADMIN) {
            teacher = currentUser;
            student = counterpart;
        } else if (counterpart.getRole() == Role.ADMIN) {
            teacher = counterpart;
            student = currentUser;
        } else if (currentUser.getRole() == Role.STUDENT) {
            student = currentUser;
            teacher = counterpart;
        } else {
            student = counterpart;
            teacher = currentUser;
        }

        ChatConversation conversation = conversationRepository
                .findByStudentIdAndTeacherId(student.getId(), teacher.getId())
                .orElseGet(() -> conversationRepository.save(ChatConversation.builder()
                        .type(ChatConversationType.DIRECT)
                        .student(student)
                        .teacher(teacher)
                        .build()));
        ensureMember(conversation, student);
        ensureMember(conversation, teacher);

        return assembler.toConversationResponse(conversation, currentUserId);
    }

    @Transactional(readOnly = true)
    public Page<ChatConversationResponse> getConversations(Long currentUserId, Pageable pageable) {
        Page<ChatConversation> page = conversationRepository.findUserConversations(currentUserId, pageable);
        List<Long> ids = page.getContent().stream().map(ChatConversation::getId).toList();
        Map<Long, List<ChatConversationMember>> membersByConversation = ids.isEmpty()
                ? Map.of()
                : memberRepository.findWithUserByConversationIdIn(ids).stream()
                        .collect(Collectors.groupingBy(m -> m.getConversation().getId(), LinkedHashMap::new, Collectors.toList()));
        return page.map(conv -> assembler.toConversationResponse(
                conv, currentUserId, membersByConversation.getOrDefault(conv.getId(), List.of())));
    }

    @Transactional(readOnly = true)
    public ChatConversationResponse getConversation(Long currentUserId, Long conversationId) {
        ChatConversation conversation = conversationRepository.findByIdWithUsers(conversationId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);
        requireMember(conversationId, currentUserId);
        return assembler.toConversationResponse(conversation, currentUserId);
    }

    // ── Reading messages ────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getMessagesBefore(Long currentUserId, Long conversationId, Long beforeId, int size) {
        ChatConversationMember member = requireMember(conversationId, currentUserId);
        int pageSize = Math.min(Math.max(1, size), pageSizeMax);
        List<ChatMessage> messages = messageRepository.findHistoryBefore(
                conversationId, beforeId, member.getClearedBeforeId(), PageRequest.of(0, pageSize));
        // The query returns newest-first (the "latest N before cursor" window); the UI renders oldest-first.
        return toAscendingResponses(messages, currentUserId);
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getMessagesAfter(Long currentUserId, Long conversationId, Long afterId, int size) {
        ChatConversationMember member = requireMember(conversationId, currentUserId);
        int pageSize = Math.min(Math.max(1, size), pageSizeMax);
        long from = Math.max(afterId != null ? afterId : 0L, member.getClearedBeforeId());
        List<ChatMessage> messages = messageRepository.findNewAfter(conversationId, from, PageRequest.of(0, pageSize));
        return messages.stream().map(m -> assembler.toMessageResponse(m, currentUserId)).toList();
    }

    /** Messages surrounding {@code messageId}, oldest first, so the client can jump to an old message. */
    @Transactional(readOnly = true)
    public ChatMessageWindowResponse getMessagesAround(Long currentUserId, Long conversationId, Long messageId, int size) {
        ChatConversationMember member = requireMember(conversationId, currentUserId);
        ChatMessage target = messageRepository.findById(messageId)
                .orElseThrow(ErrorCode.CHAT_MESSAGE_NOT_FOUND::toException);
        if (!target.getConversation().getId().equals(conversationId) || messageId <= member.getClearedBeforeId()) {
            throw ErrorCode.CHAT_MESSAGE_NOT_FOUND.toException();
        }

        int half = Math.min(Math.max(1, size), WINDOW_HALF_MAX);
        // Up to `half` older messages plus the target itself; one extra row tells whether more exist.
        List<ChatMessage> olderAndTarget = messageRepository.findHistoryBefore(
                conversationId, messageId + 1, member.getClearedBeforeId(), PageRequest.of(0, half + 2));
        boolean hasMoreBefore = olderAndTarget.size() > half + 1;
        if (hasMoreBefore) {
            olderAndTarget = olderAndTarget.subList(0, half + 1);
        }
        List<ChatMessage> newer = messageRepository.findNewAfter(conversationId, messageId, PageRequest.of(0, half + 1));
        boolean hasMoreAfter = newer.size() > half;
        if (hasMoreAfter) {
            newer = newer.subList(0, half);
        }

        List<ChatMessageResponse> window = new ArrayList<>(toAscendingResponses(olderAndTarget, currentUserId));
        newer.forEach(m -> window.add(assembler.toMessageResponse(m, currentUserId)));

        return ChatMessageWindowResponse.builder()
                .messages(window)
                .hasMoreBefore(hasMoreBefore)
                .hasMoreAfter(hasMoreAfter)
                .build();
    }

    /** Keyword search inside one conversation (text and attachment names), newest first. */
    @Transactional(readOnly = true)
    public List<ChatMessageResponse> searchMessages(Long currentUserId, Long conversationId, String query, int size) {
        ChatConversationMember member = requireMember(conversationId, currentUserId);
        String keyword = query == null ? "" : query.trim();
        if (keyword.isEmpty()) {
            return List.of();
        }
        String escaped = keyword.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        int limit = Math.min(Math.max(1, size), SEARCH_MAX_RESULTS);
        return messageRepository.search(conversationId, "%" + escaped + "%", member.getClearedBeforeId(), PageRequest.of(0, limit)).stream()
                .map(m -> assembler.toMessageResponse(m, currentUserId))
                .toList();
    }

    // ── Sending and changing messages ───────────────────────────────────────

    @Transactional
    public ChatMessageResponse sendMessage(Long currentUserId, Long conversationId, SendMessageRequest request) {
        // 1. Idempotency: a retried clientMessageId returns the stored message.
        Optional<ChatMessage> existing = messageRepository.findBySenderIdAndClientMessageId(currentUserId, request.getClientMessageId());
        if (existing.isPresent()) {
            return assembler.toMessageResponse(existing.get(), currentUserId);
        }

        // 2. Validate content & attachment
        String content = request.getContent() != null ? request.getContent().trim() : "";
        String attachmentUrl = request.getAttachmentUrl() != null ? request.getAttachmentUrl().trim() : null;
        boolean hasAttachment = attachmentUrl != null && !attachmentUrl.isEmpty();

        if (content.isEmpty() && !hasAttachment) {
            throw ErrorCode.CHAT_MESSAGE_INVALID.toException();
        }
        if (content.length() > messageMaxLength) {
            throw ErrorCode.CHAT_MESSAGE_TOO_LONG.toException();
        }
        if (hasAttachment && !attachmentUrl.startsWith(attachmentUrlPrefix)) {
            throw ErrorCode.CHAT_ATTACHMENT_INVALID.toException();
        }

        // 3. Lock the conversation row and check membership
        ChatConversation conversation = conversationRepository.findWithLockById(conversationId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);
        ChatConversationMember member = requireMember(conversationId, currentUserId);

        // 4. Permission: direct chats follow the pairing rule, group chats need a member who may still write
        requireCanSend(conversation, member.getUser());

        // 5. Rate limit
        if (!rateLimiterService.tryAcquire(currentUserId)) {
            throw new AppException(ErrorCode.CHAT_RATE_LIMIT, RetryDetails.untilNextMinute());
        }

        ChatMessage replyTo = null;
        if (request.getReplyToId() != null) {
            replyTo = messageRepository.findById(request.getReplyToId())
                    .filter(m -> m.getConversation().getId().equals(conversationId))
                    .filter(m -> m.getId() > member.getClearedBeforeId())
                    .orElseThrow(ErrorCode.CHAT_MESSAGE_NOT_FOUND::toException);
        }

        User sender = member.getUser();

        // 6. Save message
        ChatMessage message = messageRepository.save(ChatMessage.builder()
                .conversation(conversation)
                .sender(sender)
                .clientMessageId(request.getClientMessageId())
                .content(content)
                .attachmentUrl(hasAttachment ? attachmentUrl : null)
                .attachmentName(hasAttachment ? request.getAttachmentName() : null)
                .attachmentType(hasAttachment ? request.getAttachmentType() : null)
                .attachmentSize(hasAttachment ? request.getAttachmentSize() : null)
                .kind(ChatMessageKind.USER)
                .replyTo(replyTo)
                .build());

        // 7. Update conversation and the sender's read pointer
        conversation.setLastMessage(message);
        conversation.setLastMessageAt(LocalDateTime.now());
        conversationRepository.save(conversation);
        member.setLastReadId(message.getId());
        memberRepository.save(member);

        ChatMessageResponse response = assembler.toMessageResponse(message, currentUserId);
        List<Long> recipientIds = memberRepository.findUserIdsByConversationId(conversationId).stream()
                .filter(id -> !id.equals(currentUserId))
                .toList();

        // 8. Delivered after commit (realtime + push)
        eventPublisher.publishEvent(ChatMessageCreatedEvent.builder()
                .messageId(message.getId())
                .conversationId(conversationId)
                .senderId(currentUserId)
                .recipientIds(recipientIds)
                .senderName(sender.getFullName())
                .conversationName(conversation.isGroup() ? conversation.getName() : null)
                .content(content)
                .attachmentUrl(message.getAttachmentUrl())
                .attachmentType(message.getAttachmentType())
                .messageResponse(response)
                .build());

        return response;
    }

    /** The sender edits the text of their own message. */
    @Transactional
    public ChatMessageResponse editMessage(Long currentUserId, Long messageId, String newContent) {
        ChatMessage message = requireOwnMessage(currentUserId, messageId);
        if (message.getDeletedAt() != null || message.getKind() != ChatMessageKind.USER) {
            throw ErrorCode.CHAT_MESSAGE_NOT_EDITABLE.toException();
        }
        String content = newContent != null ? newContent.trim() : "";
        if (content.isEmpty() && message.getAttachmentUrl() == null) {
            throw ErrorCode.CHAT_MESSAGE_INVALID.toException();
        }
        if (content.length() > messageMaxLength) {
            throw ErrorCode.CHAT_MESSAGE_TOO_LONG.toException();
        }
        requireCanSend(message.getConversation(), message.getSender());

        if (!content.equals(message.getContent())) {
            message.setContent(content);
            message.setEditedAt(LocalDateTime.now());
            messageRepository.save(message);
            publishUpdated(message, currentUserId);
        }
        return assembler.toMessageResponse(message, currentUserId);
    }

    /** The sender recalls their message for everyone: text and attachment are removed. */
    @Transactional
    public ChatMessageResponse recallMessage(Long currentUserId, Long messageId) {
        ChatMessage message = requireOwnMessage(currentUserId, messageId);
        if (message.getKind() != ChatMessageKind.USER) {
            throw ErrorCode.CHAT_MESSAGE_NOT_EDITABLE.toException();
        }
        if (message.getDeletedAt() == null) {
            message.setDeletedAt(LocalDateTime.now());
            message.setContent("");
            message.setAttachmentUrl(null);
            message.setAttachmentName(null);
            message.setAttachmentType(null);
            message.setAttachmentSize(null);
            messageRepository.save(message);
            publishUpdated(message, currentUserId);
        }
        return assembler.toMessageResponse(message, currentUserId);
    }

    @Transactional
    public void markRead(Long currentUserId, Long conversationId, Long lastReadMessageId) {
        ChatConversationMember member = requireMember(conversationId, currentUserId);
        if (lastReadMessageId == null) {
            return;
        }
        // Never move the pointer past the newest real message (guards against client-side temporary ids).
        Long maxId = messageRepository.findMaxId(conversationId);
        if (maxId == null) {
            return;
        }
        long target = Math.min(lastReadMessageId, maxId);
        if (target <= member.getLastReadId()) {
            return;
        }

        member.setLastReadId(target);
        memberRepository.save(member);

        List<Long> otherUserIds = memberRepository.findUserIdsByConversationId(conversationId).stream()
                .filter(id -> !id.equals(currentUserId))
                .toList();
        eventPublisher.publishEvent(ChatReadEvent.builder()
                .conversationId(conversationId)
                .readerId(currentUserId)
                .otherUserIds(otherUserIds)
                .lastReadMessageId(target)
                .build());
    }

    /**
     * Deletes the chat for the current user only: everything sent so far is hidden from them and the conversation
     * leaves their list until a newer message arrives. Other members keep the full history, and the user's read
     * pointer is left alone so nobody is shown a "seen" for messages that were never read.
     */
    @Transactional
    public void clearConversation(Long currentUserId, Long conversationId) {
        ChatConversationMember member = requireMember(conversationId, currentUserId);
        Long maxId = messageRepository.findMaxId(conversationId);
        member.setClearedBeforeId(maxId != null ? maxId : 0L);
        member.setClearedAt(LocalDateTime.now());
        memberRepository.save(member);
        // Lets the user's other devices drop the conversation too.
        eventPublisher.publishEvent(ChatConversationChangedEvent.builder()
                .conversationId(conversationId)
                .userIds(List.of(currentUserId))
                .build());
    }

    @Transactional(readOnly = true)
    public ChatUnreadCountResponse getTotalUnreadCount(Long currentUserId) {
        return new ChatUnreadCountResponse(messageRepository.countTotalUnreadForUser(currentUserId));
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private ChatConversationMember requireMember(Long conversationId, Long userId) {
        return memberRepository.findByConversationIdAndUserId(conversationId, userId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);
    }

    private ChatMessage requireOwnMessage(Long currentUserId, Long messageId) {
        ChatMessage message = messageRepository.findByIdWithDetails(messageId)
                .orElseThrow(ErrorCode.CHAT_MESSAGE_NOT_FOUND::toException);
        requireMember(message.getConversation().getId(), currentUserId);
        if (!message.getSender().getId().equals(currentUserId)) {
            throw ErrorCode.CHAT_MESSAGE_FORBIDDEN.toException();
        }
        return message;
    }

    /** Direct chats follow the pairing rule; in a group a student must still hold Pro Max to write. */
    private void requireCanSend(ChatConversation conversation, User sender) {
        if (conversation.isGroup()) {
            if (!chatAccessService.canSendInGroup(sender)) {
                throw planRequired(sender);
            }
            return;
        }
        Long studentId = conversation.getStudent() != null ? conversation.getStudent().getId() : null;
        Long teacherId = conversation.getTeacher() != null ? conversation.getTeacher().getId() : null;
        if (!chatAccessService.canChat(studentId, teacherId)) {
            String reason = chatAccessService.cannotChatReason(studentId, teacherId);
            if (ChatAccessService.REASON_PLAN_REQUIRED.equals(reason)) {
                throw planRequired(sender);
            }
            throw ErrorCode.CONVERSATION_READ_ONLY.toException();
        }
    }

    /** Chat needs the student to hold Pro Max; only a student can act on the upgrade button. */
    private static AppException planRequired(User actor) {
        return new AppException(ErrorCode.CHAT_PLAN_REQUIRED, new LimitDetails(LimitType.FEATURE_PLAN, null, null,
                null, null, actor.getRole() == Role.STUDENT ? PlanName.PRO_MAX : null));
    }

    private void ensureMember(ChatConversation conversation, User user) {
        if (!memberRepository.existsByConversationIdAndUserId(conversation.getId(), user.getId())) {
            memberRepository.save(ChatConversationMember.builder()
                    .conversation(conversation)
                    .user(user)
                    .role(ChatMemberRole.MEMBER)
                    .lastReadId(0L)
                    .build());
        }
    }

    private void publishUpdated(ChatMessage message, Long currentUserId) {
        Long conversationId = message.getConversation().getId();
        eventPublisher.publishEvent(ChatMessageUpdatedEvent.builder()
                .conversationId(conversationId)
                .memberIds(memberRepository.findUserIdsByConversationId(conversationId))
                .messageResponse(assembler.toMessageResponse(message, currentUserId))
                .build());
    }

    private List<ChatMessageResponse> toAscendingResponses(List<ChatMessage> newestFirst, Long currentUserId) {
        List<ChatMessageResponse> ordered = new ArrayList<>(newestFirst.size());
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            ordered.add(assembler.toMessageResponse(newestFirst.get(i), currentUserId));
        }
        return ordered;
    }
}
