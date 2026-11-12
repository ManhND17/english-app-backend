package com.example.english_app.service.chat;

import com.example.english_app.dto.chat.*;
import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.chat.ChatMessage;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.event.chat.ChatMessageCreatedEvent;
import com.example.english_app.event.chat.ChatReadEvent;
import com.example.english_app.exception.ErrorCode;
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

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatService {

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final UserRepository userRepository;
    private final ChatAccessService chatAccessService;
    private final ChatRateLimiterService rateLimiterService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${chat.message-max-length:2000}")
    private int messageMaxLength;

    @Value("${chat.page-size-max:100}")
    private int pageSizeMax;

    @Value("${chat.attachment-url-prefix:https://res.cloudinary.com/}")
    private String attachmentUrlPrefix;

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

    @Transactional
    public ChatConversationResponse getOrCreateConversation(Long currentUserId, Long counterpartId) {
        User currentUser = userRepository.findById(currentUserId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        User counterpart = userRepository.findById(counterpartId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

        // Check permission to create conversation
        if (!chatAccessService.canChat(currentUserId, counterpartId)) {
            String reason = chatAccessService.cannotChatReason(currentUserId, counterpartId);
            if (ChatAccessService.REASON_PLAN_REQUIRED.equals(reason)) {
                throw ErrorCode.CHAT_PLAN_REQUIRED.toException();
            }
            throw ErrorCode.CHAT_NOT_ALLOWED.toException();
        }

        // Slot assignment (the entity has fixed student_id / teacher_id columns, used as two generic slots):
        // an ADMIN always takes the teacher slot; otherwise the STUDENT takes the student slot and the TEACHER
        // the teacher slot. This keeps the (student_id, teacher_id) pair deterministic so lookups stay idempotent.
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

        // Idempotent find or create
        ChatConversation conversation = conversationRepository
                .findByStudentIdAndTeacherId(student.getId(), teacher.getId())
                .orElseGet(() -> conversationRepository.save(ChatConversation.builder()
                        .student(student)
                        .teacher(teacher)
                        .studentLastReadId(0L)
                        .teacherLastReadId(0L)
                        .build()));

        return toConversationResponse(conversation, currentUserId);
    }

    @Transactional(readOnly = true)
    public Page<ChatConversationResponse> getConversations(Long currentUserId, Pageable pageable) {
        Page<ChatConversation> page = conversationRepository.findUserConversations(currentUserId, pageable);
        return page.map(conv -> toConversationResponse(conv, currentUserId));
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getMessagesBefore(Long currentUserId, Long conversationId, Long beforeId, int size) {
        ChatConversation conversation = conversationRepository.findByIdWithUsers(conversationId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);

        if (!chatAccessService.isParticipant(conversation, currentUserId)) {
            throw ErrorCode.CHAT_CONVERSATION_NOT_FOUND.toException();
        }

        int pageSize = Math.min(Math.max(1, size), pageSizeMax);
        List<ChatMessage> messages = messageRepository.findHistoryBefore(conversationId, beforeId, PageRequest.of(0, pageSize));
        // The query returns newest-first (for the "latest N before cursor" window); the UI renders
        // oldest-first top-to-bottom, so return the batch in ascending order.
        List<ChatMessageResponse> ordered = new ArrayList<>(messages.size());
        for (int i = messages.size() - 1; i >= 0; i--) {
            ordered.add(toMessageResponse(messages.get(i), currentUserId));
        }
        return ordered;
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getMessagesAfter(Long currentUserId, Long conversationId, Long afterId, int size) {
        ChatConversation conversation = conversationRepository.findByIdWithUsers(conversationId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);

        if (!chatAccessService.isParticipant(conversation, currentUserId)) {
            throw ErrorCode.CHAT_CONVERSATION_NOT_FOUND.toException();
        }

        int pageSize = Math.min(Math.max(1, size), pageSizeMax);
        List<ChatMessage> messages = messageRepository.findNewAfter(conversationId, afterId != null ? afterId : 0L, PageRequest.of(0, pageSize));
        return messages.stream().map(m -> toMessageResponse(m, currentUserId)).toList();
    }

    @Transactional
    public ChatMessageResponse sendMessage(Long currentUserId, Long conversationId, SendMessageRequest request) {
        // 1. Idempotency check: if clientMessageId already sent by this sender, return it directly
        Optional<ChatMessage> existing = messageRepository.findBySenderIdAndClientMessageId(currentUserId, request.getClientMessageId());
        if (existing.isPresent()) {
            return toMessageResponse(existing.get(), currentUserId);
        }

        // 2. Validate content & attachment
        String content = request.getContent() != null ? request.getContent().trim() : "";
        String attachmentUrl = request.getAttachmentUrl() != null ? request.getAttachmentUrl().trim() : null;

        if (content.isEmpty() && (attachmentUrl == null || attachmentUrl.isEmpty())) {
            throw ErrorCode.CHAT_MESSAGE_INVALID.toException();
        }

        if (content.length() > messageMaxLength) {
            throw ErrorCode.CHAT_MESSAGE_TOO_LONG.toException();
        }

        if (attachmentUrl != null && !attachmentUrl.isEmpty() && !attachmentUrl.startsWith(attachmentUrlPrefix)) {
            throw ErrorCode.CHAT_ATTACHMENT_INVALID.toException();
        }

        // 3. Lock conversation row
        ChatConversation conversation = conversationRepository.findWithLockById(conversationId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);

        if (!chatAccessService.isParticipant(conversation, currentUserId)) {
            throw ErrorCode.CHAT_CONVERSATION_NOT_FOUND.toException();
        }

        // 4. Permission check
        Long studentId = conversation.getStudent().getId();
        Long teacherId = conversation.getTeacher().getId();
        if (!chatAccessService.canChat(studentId, teacherId)) {
            String reason = chatAccessService.cannotChatReason(studentId, teacherId);
            if ("PLAN_REQUIRED".equals(reason)) {
                throw ErrorCode.CHAT_PLAN_REQUIRED.toException();
            }
            throw ErrorCode.CONVERSATION_READ_ONLY.toException();
        }

        // 5. Rate limit check
        if (!rateLimiterService.tryAcquire(currentUserId)) {
            throw ErrorCode.CHAT_RATE_LIMIT.toException();
        }

        User sender = userRepository.findById(currentUserId)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);

        // 6. Save message
        boolean hasAttachment = attachmentUrl != null && !attachmentUrl.isEmpty();
        ChatMessage message = ChatMessage.builder()
                .conversation(conversation)
                .sender(sender)
                .clientMessageId(request.getClientMessageId())
                .content(content)
                .attachmentUrl(attachmentUrl)
                .attachmentName(hasAttachment ? request.getAttachmentName() : null)
                .attachmentType(hasAttachment ? request.getAttachmentType() : null)
                .attachmentSize(hasAttachment ? request.getAttachmentSize() : null)
                .build();

        message = messageRepository.save(message);

        // 7. Update conversation last message & sender's read pointer
        conversation.setLastMessage(message);
        conversation.setLastMessageAt(LocalDateTime.now());
        if (currentUserId.equals(studentId)) {
            conversation.setStudentLastReadId(message.getId());
        } else {
            conversation.setTeacherLastReadId(message.getId());
        }
        conversationRepository.save(conversation);

        ChatMessageResponse response = toMessageResponse(message, currentUserId);
        Long recipientId = currentUserId.equals(studentId) ? teacherId : studentId;

        // 8. Publish transaction AFTER_COMMIT event for Realtime + FCM delivery
        eventPublisher.publishEvent(ChatMessageCreatedEvent.builder()
                .messageId(message.getId())
                .conversationId(conversationId)
                .senderId(currentUserId)
                .recipientId(recipientId)
                .senderName(sender.getFullName())
                .content(content)
                .attachmentUrl(attachmentUrl)
                .messageResponse(response)
                .build());

        return response;
    }

    @Transactional
    public void markRead(Long currentUserId, Long conversationId, Long lastReadMessageId) {
        ChatConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(ErrorCode.CHAT_CONVERSATION_NOT_FOUND::toException);

        if (!chatAccessService.isParticipant(conversation, currentUserId)) {
            throw ErrorCode.CHAT_CONVERSATION_NOT_FOUND.toException();
        }

        boolean updated = false;
        boolean isStudent = conversation.getStudent().getId().equals(currentUserId);
        Long otherUserId = isStudent ? conversation.getTeacher().getId() : conversation.getStudent().getId();

        if (isStudent) {
            if (lastReadMessageId > conversation.getStudentLastReadId()) {
                conversation.setStudentLastReadId(lastReadMessageId);
                updated = true;
            }
        } else {
            if (lastReadMessageId > conversation.getTeacherLastReadId()) {
                conversation.setTeacherLastReadId(lastReadMessageId);
                updated = true;
            }
        }

        if (updated) {
            conversationRepository.save(conversation);
            eventPublisher.publishEvent(ChatReadEvent.builder()
                    .conversationId(conversationId)
                    .readerId(currentUserId)
                    .otherUserId(otherUserId)
                    .lastReadMessageId(lastReadMessageId)
                    .build());
        }
    }

    @Transactional(readOnly = true)
    public ChatUnreadCountResponse getTotalUnreadCount(Long currentUserId) {
        long count = messageRepository.countTotalUnreadForUser(currentUserId);
        return new ChatUnreadCountResponse(count);
    }

    private ChatConversationResponse toConversationResponse(ChatConversation conv, Long currentUserId) {
        boolean isStudent = conv.getStudent().getId().equals(currentUserId);
        User counterpart = isStudent ? conv.getTeacher() : conv.getStudent();

        Long lastReadId = isStudent ? conv.getStudentLastReadId() : conv.getTeacherLastReadId();
        long unreadCount = messageRepository.countUnread(conv.getId(), lastReadId, currentUserId);
        boolean canSend = chatAccessService.canChat(conv.getStudent().getId(), conv.getTeacher().getId());

        String lastContent = null;
        Long lastId = null;
        if (conv.getLastMessage() != null) {
            lastId = conv.getLastMessage().getId();
            lastContent = conv.getLastMessage().getContent();
            if ((lastContent == null || lastContent.isBlank()) && conv.getLastMessage().getAttachmentUrl() != null) {
                lastContent = attachmentPreview(conv.getLastMessage().getAttachmentType());
            }
        }

        return ChatConversationResponse.builder()
                .id(conv.getId())
                .counterpartId(counterpart.getId())
                .counterpartName(counterpart.getFullName())
                .counterpartEmail(counterpart.getEmail())
                .counterpartAvatar(counterpart.getAvatarUrl())
                .counterpartRole(counterpart.getRole())
                .lastMessageId(lastId)
                .lastMessageContent(lastContent)
                .lastMessageAt(conv.getLastMessageAt())
                .unreadCount(unreadCount)
                .canSend(canSend)
                .build();
    }

    private ChatMessageResponse toMessageResponse(ChatMessage message, Long currentUserId) {
        return ChatMessageResponse.builder()
                .id(message.getId())
                .conversationId(message.getConversation().getId())
                .senderId(message.getSender().getId())
                .senderName(message.getSender().getFullName())
                .senderAvatar(message.getSender().getAvatarUrl())
                .clientMessageId(message.getClientMessageId())
                .content(message.getContent())
                .attachmentUrl(message.getAttachmentUrl())
                .attachmentName(message.getAttachmentName())
                .attachmentType(message.getAttachmentType())
                .attachmentSize(message.getAttachmentSize())
                .createdAt(message.getCreatedAt())
                .isMine(message.getSender().getId().equals(currentUserId))
                .build();
    }

    /** Short preview label for a conversation whose last message is an attachment with no text. */
    private String attachmentPreview(String attachmentType) {
        if (attachmentType == null) {
            return "[Tệp đính kèm]";
        }
        return switch (attachmentType) {
            case "IMAGE" -> "[Hình ảnh]";
            case "VIDEO" -> "[Video]";
            case "AUDIO" -> "[Tệp âm thanh]";
            default -> "[Tệp đính kèm]";
        };
    }
}

