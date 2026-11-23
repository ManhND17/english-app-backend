package com.example.english_app.service.chat;

import com.example.english_app.dto.chat.ChatMessageResponse;
import com.example.english_app.dto.chat.ChatUnreadCountResponse;
import com.example.english_app.dto.chat.SendMessageRequest;
import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.chat.ChatConversationMember;
import com.example.english_app.entity.chat.ChatMessage;
import com.example.english_app.entity.enums.ChatConversationType;
import com.example.english_app.entity.enums.ChatMemberRole;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private ChatConversationRepository conversationRepository;
    @Mock
    private ChatConversationMemberRepository memberRepository;
    @Mock
    private ChatMessageRepository messageRepository;
    @Mock
    private CourseStudentRepository courseStudentRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ChatAccessService chatAccessService;
    @Mock
    private ChatRateLimiterService rateLimiterService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ChatService chatService;

    private User student;
    private User teacher;
    private ChatConversation conversation;
    private ChatConversationMember studentMember;

    @BeforeEach
    void setUp() {
        ChatResponseAssembler assembler = new ChatResponseAssembler(memberRepository, messageRepository, chatAccessService);
        chatService = new ChatService(conversationRepository, memberRepository, messageRepository, courseStudentRepository,
                userRepository, chatAccessService, rateLimiterService, assembler, eventPublisher);
        ReflectionTestUtils.setField(chatService, "messageMaxLength", 2000);
        ReflectionTestUtils.setField(chatService, "pageSizeMax", 100);
        ReflectionTestUtils.setField(chatService, "attachmentUrlPrefix", "https://res.cloudinary.com/");

        student = User.builder().id(100L).email("student@test.com").fullName("Student One").role(Role.STUDENT).build();
        teacher = User.builder().id(200L).email("teacher@test.com").fullName("Teacher One").role(Role.TEACHER).build();

        conversation = ChatConversation.builder()
                .id(1L)
                .type(ChatConversationType.DIRECT)
                .student(student)
                .teacher(teacher)
                .lastMessageAt(LocalDateTime.now())
                .build();

        studentMember = ChatConversationMember.builder()
                .id(11L).conversation(conversation).user(student).role(ChatMemberRole.MEMBER).lastReadId(0L).build();
    }

    private SendMessageRequest text(String content) {
        return SendMessageRequest.builder().clientMessageId(UUID.randomUUID()).content(content).build();
    }

    private ChatMessage message(long id, User sender, String content) {
        return ChatMessage.builder()
                .id(id).conversation(conversation).sender(sender)
                .clientMessageId(UUID.randomUUID()).content(content).createdAt(LocalDateTime.now())
                .build();
    }

    // ── sendMessage ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("sendMessage: trả về tin đã có khi clientMessageId trùng (idempotent)")
    void sendMessage_DuplicateClientMessageId_ReturnsExisting() {
        SendMessageRequest request = text("Hello teacher");
        ChatMessage existing = message(50L, student, "Hello teacher");
        when(messageRepository.findBySenderIdAndClientMessageId(100L, request.getClientMessageId()))
                .thenReturn(Optional.of(existing));

        ChatMessageResponse response = chatService.sendMessage(100L, 1L, request);

        assertThat(response.getId()).isEqualTo(50L);
        verify(messageRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("sendMessage: CHAT_MESSAGE_INVALID khi nội dung và tệp đều rỗng")
    void sendMessage_Empty_Throws() {
        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.sendMessage(100L, 1L, text("   ")))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_MESSAGE_INVALID);
    }

    @Test
    @DisplayName("sendMessage: CHAT_MESSAGE_TOO_LONG khi vượt giới hạn ký tự")
    void sendMessage_TooLong_Throws() {
        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.sendMessage(100L, 1L, text("A".repeat(2001))))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_MESSAGE_TOO_LONG);
    }

    @Test
    @DisplayName("sendMessage: hội thoại 1-1 không còn quyền -> CONVERSATION_READ_ONLY")
    void sendMessage_DirectNoAccess_ThrowsReadOnly() {
        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(1L)).thenReturn(Optional.of(conversation));
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(chatAccessService.canChat(100L, 200L)).thenReturn(false);
        when(chatAccessService.cannotChatReason(100L, 200L)).thenReturn("NOT_ALLOWED");

        assertThatThrownBy(() -> chatService.sendMessage(100L, 1L, text("Xin chào")))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONVERSATION_READ_ONLY);
    }

    @Test
    @DisplayName("sendMessage: không phải thành viên -> CHAT_CONVERSATION_NOT_FOUND")
    void sendMessage_NotMember_Throws() {
        when(messageRepository.findBySenderIdAndClientMessageId(eq(999L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(1L)).thenReturn(Optional.of(conversation));
        when(memberRepository.findByConversationIdAndUserId(1L, 999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.sendMessage(999L, 1L, text("Xin chào")))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_CONVERSATION_NOT_FOUND);
    }

    @Test
    @DisplayName("sendMessage: CHAT_RATE_LIMIT khi gửi quá nhanh")
    void sendMessage_RateLimited_Throws() {
        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(1L)).thenReturn(Optional.of(conversation));
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(chatAccessService.canChat(100L, 200L)).thenReturn(true);
        when(rateLimiterService.tryAcquire(100L)).thenReturn(false);

        assertThatThrownBy(() -> chatService.sendMessage(100L, 1L, text("Xin chào")))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_RATE_LIMIT);
    }

    @Test
    @DisplayName("sendMessage: thành công, cập nhật con trỏ đã đọc của người gửi và gửi sự kiện tới người nhận")
    void sendMessage_Success_SavesAndEmitsEvent() {
        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(1L)).thenReturn(Optional.of(conversation));
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(chatAccessService.canChat(100L, 200L)).thenReturn(true);
        when(rateLimiterService.tryAcquire(100L)).thenReturn(true);
        when(messageRepository.save(any(ChatMessage.class))).thenAnswer(inv -> {
            ChatMessage m = inv.getArgument(0);
            m.setId(10L);
            m.setCreatedAt(LocalDateTime.now());
            return m;
        });
        when(memberRepository.findUserIdsByConversationId(1L)).thenReturn(List.of(100L, 200L));

        ChatMessageResponse response = chatService.sendMessage(100L, 1L, text("Em chào cô ạ"));

        assertThat(response.getId()).isEqualTo(10L);
        assertThat(response.getContent()).isEqualTo("Em chào cô ạ");
        assertThat(studentMember.getLastReadId()).isEqualTo(10L);
        assertThat(conversation.getLastMessage().getId()).isEqualTo(10L);

        ArgumentCaptor<ChatMessageCreatedEvent> captor = ArgumentCaptor.forClass(ChatMessageCreatedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().getRecipientIds()).containsExactly(200L);
    }

    @Test
    @DisplayName("sendMessage: nhóm chat dùng quyền gửi trong nhóm, không dùng quy tắc cặp 1-1")
    void sendMessage_Group_UsesGroupRule() {
        ChatConversation group = ChatConversation.builder().id(2L).type(ChatConversationType.GROUP).name("Khóa học A").build();
        ChatConversationMember member = ChatConversationMember.builder()
                .id(21L).conversation(group).user(student).role(ChatMemberRole.MEMBER).lastReadId(0L).build();
        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(2L)).thenReturn(Optional.of(group));
        when(memberRepository.findByConversationIdAndUserId(2L, 100L)).thenReturn(Optional.of(member));
        when(chatAccessService.canSendInGroup(student)).thenReturn(true);
        when(rateLimiterService.tryAcquire(100L)).thenReturn(true);
        when(messageRepository.save(any(ChatMessage.class))).thenAnswer(inv -> {
            ChatMessage m = inv.getArgument(0);
            m.setId(30L);
            return m;
        });
        when(memberRepository.findUserIdsByConversationId(2L)).thenReturn(List.of(100L, 200L, 300L));

        chatService.sendMessage(100L, 2L, text("Chào cả khóa học"));

        verify(chatAccessService, never()).canChat(anyLong(), anyLong());
        ArgumentCaptor<ChatMessageCreatedEvent> captor = ArgumentCaptor.forClass(ChatMessageCreatedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().getRecipientIds()).containsExactlyInAnyOrder(200L, 300L);
        assertThat(captor.getValue().getConversationName()).isEqualTo("Khóa học A");
    }

    @Test
    @DisplayName("sendMessage: học viên hết Pro Max chỉ được xem trong nhóm -> CHAT_PLAN_REQUIRED")
    void sendMessage_GroupStudentWithoutProMax_Throws() {
        ChatConversation group = ChatConversation.builder().id(2L).type(ChatConversationType.GROUP).name("Khóa học A").build();
        ChatConversationMember member = ChatConversationMember.builder()
                .id(21L).conversation(group).user(student).role(ChatMemberRole.MEMBER).lastReadId(0L).build();
        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(2L)).thenReturn(Optional.of(group));
        when(memberRepository.findByConversationIdAndUserId(2L, 100L)).thenReturn(Optional.of(member));
        when(chatAccessService.canSendInGroup(student)).thenReturn(false);

        assertThatThrownBy(() -> chatService.sendMessage(100L, 2L, text("Chào cả khóa học")))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_PLAN_REQUIRED);
        verify(messageRepository, never()).save(any());
    }

    @Test
    @DisplayName("sendMessage: trả lời tin nhắn ở hội thoại khác -> CHAT_MESSAGE_NOT_FOUND")
    void sendMessage_ReplyToOtherConversation_Throws() {
        ChatConversation other = ChatConversation.builder().id(9L).type(ChatConversationType.DIRECT).build();
        ChatMessage foreign = ChatMessage.builder().id(77L).conversation(other).sender(teacher).content("x").build();
        SendMessageRequest request = text("Trả lời");
        request.setReplyToId(77L);

        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(1L)).thenReturn(Optional.of(conversation));
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(chatAccessService.canChat(100L, 200L)).thenReturn(true);
        when(rateLimiterService.tryAcquire(100L)).thenReturn(true);
        when(messageRepository.findById(77L)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> chatService.sendMessage(100L, 1L, request))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_MESSAGE_NOT_FOUND);
    }

    // ── edit / recall ───────────────────────────────────────────────────────

    @Test
    @DisplayName("editMessage: người gửi sửa được, ghi editedAt và phát sự kiện cập nhật")
    void editMessage_Own_UpdatesContent() {
        ChatMessage own = message(5L, student, "Cũ");
        when(messageRepository.findByIdWithDetails(5L)).thenReturn(Optional.of(own));
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(chatAccessService.canChat(100L, 200L)).thenReturn(true);
        when(memberRepository.findUserIdsByConversationId(1L)).thenReturn(List.of(100L, 200L));

        ChatMessageResponse response = chatService.editMessage(100L, 5L, "  Mới  ");

        assertThat(response.getContent()).isEqualTo("Mới");
        assertThat(response.getEditedAt()).isNotNull();
        verify(eventPublisher).publishEvent(any(ChatMessageUpdatedEvent.class));
    }

    @Test
    @DisplayName("editMessage: sửa tin của người khác -> CHAT_MESSAGE_FORBIDDEN")
    void editMessage_Others_Forbidden() {
        ChatMessage theirs = message(6L, teacher, "Của giáo viên");
        when(messageRepository.findByIdWithDetails(6L)).thenReturn(Optional.of(theirs));
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));

        assertThatThrownBy(() -> chatService.editMessage(100L, 6L, "Sửa"))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_MESSAGE_FORBIDDEN);
    }

    @Test
    @DisplayName("editMessage: tin đã thu hồi -> CHAT_MESSAGE_NOT_EDITABLE")
    void editMessage_Recalled_NotEditable() {
        ChatMessage recalled = message(7L, student, "");
        recalled.setDeletedAt(LocalDateTime.now());
        when(messageRepository.findByIdWithDetails(7L)).thenReturn(Optional.of(recalled));
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));

        assertThatThrownBy(() -> chatService.editMessage(100L, 7L, "Sửa"))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_MESSAGE_NOT_EDITABLE);
    }

    @Test
    @DisplayName("recallMessage: xóa nội dung và tệp, trả về deleted=true")
    void recallMessage_ClearsContent() {
        ChatMessage own = message(8L, student, "Bí mật");
        own.setAttachmentUrl("https://res.cloudinary.com/x.png");
        own.setAttachmentType("IMAGE");
        when(messageRepository.findByIdWithDetails(8L)).thenReturn(Optional.of(own));
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(memberRepository.findUserIdsByConversationId(1L)).thenReturn(List.of(100L, 200L));

        ChatMessageResponse response = chatService.recallMessage(100L, 8L);

        assertThat(response.isDeleted()).isTrue();
        assertThat(response.getContent()).isEmpty();
        assertThat(response.getAttachmentUrl()).isNull();
        assertThat(own.getContent()).isEmpty();
        assertThat(own.getAttachmentUrl()).isNull();
        verify(eventPublisher).publishEvent(any(ChatMessageUpdatedEvent.class));
    }

    // ── reading ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("getMessagesBefore: trả về thứ tự cũ -> mới")
    void getMessagesBefore_ReturnsAscending() {
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(messageRepository.findHistoryBefore(eq(1L), eq(null), eq(0L), any(Pageable.class)))
                .thenReturn(List.of(message(3L, teacher, "c"), message(2L, student, "b"), message(1L, teacher, "a")));

        List<ChatMessageResponse> result = chatService.getMessagesBefore(100L, 1L, null, 30);

        assertThat(result).extracting(ChatMessageResponse::getId).containsExactly(1L, 2L, 3L);
    }

    // ── clearConversation ("Xóa đoạn chat") ─────────────────────────────────

    @Test
    @DisplayName("clearConversation: ẩn tới tin mới nhất, giữ nguyên con trỏ đã đọc, chỉ báo cho chính người dùng")
    void clearConversation_HidesHistoryForUserOnly() {
        studentMember.setLastReadId(10L);
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(messageRepository.findMaxId(1L)).thenReturn(42L);

        chatService.clearConversation(100L, 1L);

        assertThat(studentMember.getClearedBeforeId()).isEqualTo(42L);
        assertThat(studentMember.getClearedAt()).isNotNull();
        assertThat(studentMember.getLastReadId()).isEqualTo(10L);
        verify(memberRepository).save(studentMember);
        ArgumentCaptor<ChatConversationChangedEvent> captor = ArgumentCaptor.forClass(ChatConversationChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().getUserIds()).containsExactly(100L);
    }

    @Test
    @DisplayName("clearConversation: hội thoại chưa có tin vẫn được đánh dấu đã xóa")
    void clearConversation_EmptyConversation() {
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(messageRepository.findMaxId(1L)).thenReturn(null);

        chatService.clearConversation(100L, 1L);

        assertThat(studentMember.getClearedBeforeId()).isZero();
        assertThat(studentMember.getClearedAt()).isNotNull();
    }

    @Test
    @DisplayName("Sau khi xóa đoạn chat: lịch sử, lấy bù và nhảy tới tin đều không trả tin đã ẩn")
    void clearedHistory_IsHiddenEverywhere() {
        studentMember.setClearedBeforeId(42L);
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(messageRepository.findHistoryBefore(eq(1L), eq(null), eq(42L), any(Pageable.class))).thenReturn(List.of());
        when(messageRepository.findNewAfter(eq(1L), eq(42L), any(Pageable.class))).thenReturn(List.of());
        when(messageRepository.findById(40L)).thenReturn(Optional.of(message(40L, teacher, "cũ")));

        chatService.getMessagesBefore(100L, 1L, null, 30);
        chatService.getMessagesAfter(100L, 1L, 5L, 30);

        verify(messageRepository).findHistoryBefore(eq(1L), eq(null), eq(42L), any(Pageable.class));
        verify(messageRepository).findNewAfter(eq(1L), eq(42L), any(Pageable.class));
        assertThatThrownBy(() -> chatService.getMessagesAround(100L, 1L, 40L, 20))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_MESSAGE_NOT_FOUND);
    }

    @Test
    @DisplayName("searchMessages: escape ký tự đặc biệt của LIKE và chuyển chữ thường")
    void searchMessages_EscapesPattern() {
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(messageRepository.search(eq(1L), any(), eq(0L), any(Pageable.class))).thenReturn(List.of());

        chatService.searchMessages(100L, 1L, "  50%_Bài ", 20);

        verify(messageRepository).search(eq(1L), eq("%50\\%\\_bài%"), eq(0L), any(Pageable.class));
    }

    @Test
    @DisplayName("searchMessages: từ khóa rỗng trả về danh sách rỗng")
    void searchMessages_BlankQuery_ReturnsEmpty() {
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));

        assertThat(chatService.searchMessages(100L, 1L, "   ", 20)).isEmpty();
        verify(messageRepository, never()).search(anyLong(), any(), anyLong(), any());
    }

    // ── markRead ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("markRead: tăng con trỏ và báo cho thành viên khác")
    void markRead_AdvancesPointer() {
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(messageRepository.findMaxId(1L)).thenReturn(20L);
        when(memberRepository.findUserIdsByConversationId(1L)).thenReturn(List.of(100L, 200L));

        chatService.markRead(100L, 1L, 15L);

        assertThat(studentMember.getLastReadId()).isEqualTo(15L);
        ArgumentCaptor<ChatReadEvent> captor = ArgumentCaptor.forClass(ChatReadEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().getOtherUserIds()).containsExactly(200L);
    }

    @Test
    @DisplayName("markRead: không lùi con trỏ")
    void markRead_SmallerPointer_NoChange() {
        studentMember.setLastReadId(20L);
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(messageRepository.findMaxId(1L)).thenReturn(25L);

        chatService.markRead(100L, 1L, 15L);

        assertThat(studentMember.getLastReadId()).isEqualTo(20L);
        verify(memberRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("markRead: id tạm phía client lớn bất thường bị giới hạn về id tin mới nhất")
    void markRead_ClampsToNewestMessage() {
        when(memberRepository.findByConversationIdAndUserId(1L, 100L)).thenReturn(Optional.of(studentMember));
        when(messageRepository.findMaxId(1L)).thenReturn(42L);
        when(memberRepository.findUserIdsByConversationId(1L)).thenReturn(List.of(100L, 200L));

        chatService.markRead(100L, 1L, 1_731_000_000_000L);

        assertThat(studentMember.getLastReadId()).isEqualTo(42L);
    }

    @Test
    @DisplayName("getTotalUnreadCount: tổng tin chưa đọc")
    void getTotalUnreadCount_ReturnsSum() {
        when(messageRepository.countTotalUnreadForUser(100L)).thenReturn(7L);

        ChatUnreadCountResponse response = chatService.getTotalUnreadCount(100L);

        assertThat(response.getUnreadCount()).isEqualTo(7L);
    }
}
