package com.example.english_app.service.chat;

import com.example.english_app.dto.chat.ChatMessageResponse;
import com.example.english_app.dto.chat.ChatUnreadCountResponse;
import com.example.english_app.dto.chat.SendMessageRequest;
import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.chat.ChatMessage;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.event.chat.ChatMessageCreatedEvent;
import com.example.english_app.event.chat.ChatReadEvent;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.chat.ChatConversationRepository;
import com.example.english_app.repository.chat.ChatMessageRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private ChatConversationRepository conversationRepository;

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

    @InjectMocks
    private ChatService chatService;

    private User student;
    private User teacher;
    private ChatConversation conversation;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(chatService, "messageMaxLength", 2000);
        ReflectionTestUtils.setField(chatService, "pageSizeMax", 100);
        ReflectionTestUtils.setField(chatService, "attachmentUrlPrefix", "https://res.cloudinary.com/");

        student = User.builder()
                .id(100L)
                .email("student@test.com")
                .fullName("Student One")
                .role(Role.STUDENT)
                .build();

        teacher = User.builder()
                .id(200L)
                .email("teacher@test.com")
                .fullName("Teacher One")
                .role(Role.TEACHER)
                .build();

        conversation = ChatConversation.builder()
                .id(1L)
                .student(student)
                .teacher(teacher)
                .studentLastReadId(0L)
                .teacherLastReadId(0L)
                .lastMessageAt(LocalDateTime.now())
                .build();
    }

    @Test
    @DisplayName("sendMessage: trả về tin nhắn đã có nếu clientMessageId bị trùng lặp (Idempotent)")
    void sendMessage_DuplicateClientMessageId_ReturnsExistingMessage() {
        UUID clientMsgId = UUID.randomUUID();
        SendMessageRequest request = SendMessageRequest.builder()
                .clientMessageId(clientMsgId)
                .content("Hello teacher")
                .build();

        ChatMessage existingMessage = ChatMessage.builder()
                .id(50L)
                .conversation(conversation)
                .sender(student)
                .clientMessageId(clientMsgId)
                .content("Hello teacher")
                .createdAt(LocalDateTime.now())
                .build();

        when(messageRepository.findBySenderIdAndClientMessageId(100L, clientMsgId))
                .thenReturn(Optional.of(existingMessage));

        ChatMessageResponse response = chatService.sendMessage(100L, 1L, request);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(50L);
        assertThat(response.getContent()).isEqualTo("Hello teacher");
        assertThat(response.isMine()).isTrue();

        verify(messageRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("sendMessage: ném CHAT_MESSAGE_INVALID khi nội dung và ảnh đều rỗng")
    void sendMessage_EmptyContentAndAttachment_ThrowsException() {
        SendMessageRequest request = SendMessageRequest.builder()
                .clientMessageId(UUID.randomUUID())
                .content("   ")
                .attachmentUrl("")
                .build();

        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.sendMessage(100L, 1L, request))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_MESSAGE_INVALID);
    }

    @Test
    @DisplayName("sendMessage: ném CHAT_MESSAGE_TOO_LONG khi nội dung vượt quá giới hạn ký tự")
    void sendMessage_ContentTooLong_ThrowsException() {
        String longContent = "A".repeat(2001);
        SendMessageRequest request = SendMessageRequest.builder()
                .clientMessageId(UUID.randomUUID())
                .content(longContent)
                .build();

        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.sendMessage(100L, 1L, request))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_MESSAGE_TOO_LONG);
    }

    @Test
    @DisplayName("sendMessage: ném CONVERSATION_READ_ONLY khi khóa học đã kết thúc hoặc không còn quyền chat")
    void sendMessage_CourseEndedOrNoAccess_ThrowsReadOnlyException() {
        SendMessageRequest request = SendMessageRequest.builder()
                .clientMessageId(UUID.randomUUID())
                .content("Xin chào")
                .build();

        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(1L)).thenReturn(Optional.of(conversation));
        when(chatAccessService.isParticipant(conversation, 100L)).thenReturn(true);
        when(chatAccessService.canChat(100L, 200L)).thenReturn(false);
        when(chatAccessService.cannotChatReason(100L, 200L)).thenReturn("NOT_ALLOWED");

        assertThatThrownBy(() -> chatService.sendMessage(100L, 1L, request))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONVERSATION_READ_ONLY);
    }

    @Test
    @DisplayName("sendMessage: ném CHAT_RATE_LIMIT khi gửi quá 20 tin/phút")
    void sendMessage_RateLimitExceeded_ThrowsRateLimitException() {
        SendMessageRequest request = SendMessageRequest.builder()
                .clientMessageId(UUID.randomUUID())
                .content("Xin chào")
                .build();

        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(1L)).thenReturn(Optional.of(conversation));
        when(chatAccessService.isParticipant(conversation, 100L)).thenReturn(true);
        when(chatAccessService.canChat(100L, 200L)).thenReturn(true);
        when(rateLimiterService.tryAcquire(100L)).thenReturn(false);

        assertThatThrownBy(() -> chatService.sendMessage(100L, 1L, request))
                .isInstanceOf(AppException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHAT_RATE_LIMIT);
    }

    @Test
    @DisplayName("sendMessage: gửi thành công, cập nhật lastRead và bắn ChatMessageCreatedEvent")
    void sendMessage_Success_SavesAndEmitsEvent() {
        UUID clientMsgId = UUID.randomUUID();
        SendMessageRequest request = SendMessageRequest.builder()
                .clientMessageId(clientMsgId)
                .content("Em chào cô ạ")
                .build();

        when(messageRepository.findBySenderIdAndClientMessageId(eq(100L), any())).thenReturn(Optional.empty());
        when(conversationRepository.findWithLockById(1L)).thenReturn(Optional.of(conversation));
        when(chatAccessService.isParticipant(conversation, 100L)).thenReturn(true);
        when(chatAccessService.canChat(100L, 200L)).thenReturn(true);
        when(rateLimiterService.tryAcquire(100L)).thenReturn(true);
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));

        ChatMessage savedMessage = ChatMessage.builder()
                .id(10L)
                .conversation(conversation)
                .sender(student)
                .clientMessageId(clientMsgId)
                .content("Em chào cô ạ")
                .createdAt(LocalDateTime.now())
                .build();

        when(messageRepository.save(any(ChatMessage.class))).thenReturn(savedMessage);

        ChatMessageResponse response = chatService.sendMessage(100L, 1L, request);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(10L);
        assertThat(response.getContent()).isEqualTo("Em chào cô ạ");
        assertThat(conversation.getStudentLastReadId()).isEqualTo(10L);

        verify(messageRepository).save(any(ChatMessage.class));
        verify(conversationRepository).save(conversation);
        verify(eventPublisher).publishEvent(any(ChatMessageCreatedEvent.class));
    }

    @Test
    @DisplayName("markRead: tăng con trỏ lastReadId và bắn ChatReadEvent khi lastRead lớn hơn hiện tại")
    void markRead_AdvancesPointerAndEmitsEvent() {
        when(conversationRepository.findById(1L)).thenReturn(Optional.of(conversation));
        when(chatAccessService.isParticipant(conversation, 100L)).thenReturn(true);

        chatService.markRead(100L, 1L, 15L);

        assertThat(conversation.getStudentLastReadId()).isEqualTo(15L);
        verify(conversationRepository).save(conversation);
        verify(eventPublisher).publishEvent(any(ChatReadEvent.class));
    }

    @Test
    @DisplayName("markRead: không cập nhật nếu lastReadId nhỏ hơn con trỏ hiện tại")
    void markRead_SmallerPointer_DoesNotUpdate() {
        conversation.setStudentLastReadId(20L);
        when(conversationRepository.findById(1L)).thenReturn(Optional.of(conversation));
        when(chatAccessService.isParticipant(conversation, 100L)).thenReturn(true);

        chatService.markRead(100L, 1L, 15L);

        assertThat(conversation.getStudentLastReadId()).isEqualTo(20L);
        verify(conversationRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("getTotalUnreadCount: tính tổng số tin nhắn chưa đọc của người dùng")
    void getTotalUnreadCount_ReturnsSum() {
        when(messageRepository.countTotalUnreadForUser(100L)).thenReturn(7L);

        ChatUnreadCountResponse response = chatService.getTotalUnreadCount(100L);

        assertThat(response).isNotNull();
        assertThat(response.getUnreadCount()).isEqualTo(7L);
    }
}
