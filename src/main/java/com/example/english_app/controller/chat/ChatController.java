package com.example.english_app.controller.chat;

import com.example.english_app.dto.chat.*;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.chat.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.example.english_app.service.chat.ChatAttachmentService;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@Tag(name = "Chat", description = "Teacher - Student Pro Max Chat API")
@PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'ADMIN')")
public class ChatController {

    private final ChatService chatService;
    private final ChatAttachmentService chatAttachmentService;
    private final UserRepository userRepository;

    @GetMapping("/contacts")
    @Operation(summary = "Danh sách danh bạ có thể chat", description = "Giáo viên thấy học viên Pro Max đang học; Học viên Pro Max thấy giáo viên các lớp mình đang học.")
    public ResponseEntity<ApiResponse<List<ChatContactResponse>>> getContacts(Authentication authentication) {
        Long userId = extractUserId(authentication);
        List<ChatContactResponse> contacts = chatService.getContacts(userId);
        return ResponseEntity.ok(ApiResponse.success(contacts));
    }

    @PostMapping("/conversations")
    @Operation(summary = "Mở hoặc tạo mới cuộc trò chuyện với đối phương", description = "Đảm bảo idempotency: nếu hội thoại đã tồn tại thì trả về hội thoại hiện tại.")
    public ResponseEntity<ApiResponse<ChatConversationResponse>> startConversation(
            Authentication authentication,
            @Valid @RequestBody StartConversationRequest request
    ) {
        Long userId = extractUserId(authentication);
        ChatConversationResponse conversation = chatService.getOrCreateConversation(userId, request.getCounterpartId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(conversation));
    }

    @GetMapping("/conversations")
    @Operation(summary = "Danh sách cuộc trò chuyện của người dùng", description = "Sắp xếp theo tin nhắn mới nhất giảm dần.")
    public ResponseEntity<ApiResponse<PageResponse<ChatConversationResponse>>> getConversations(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Long userId = extractUserId(authentication);
        Page<ChatConversationResponse> pageResult = chatService.getConversations(userId, PageRequest.of(page, size));
        return ResponseEntity.ok(ApiResponse.success(PageResponse.of(pageResult)));
    }

    @GetMapping("/conversations/{id}/messages")
    @Operation(summary = "Lấy lịch sử tin nhắn", description = "Hỗ trợ cursor pagination theo before (tin cũ hơn) hoặc after (tin mới hơn).")
    public ResponseEntity<ApiResponse<List<ChatMessageResponse>>> getMessages(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam(required = false) Long before,
            @RequestParam(required = false) Long after,
            @RequestParam(defaultValue = "30") int size
    ) {
        Long userId = extractUserId(authentication);
        List<ChatMessageResponse> messages;
        if (after != null) {
            messages = chatService.getMessagesAfter(userId, id, after, size);
        } else {
            messages = chatService.getMessagesBefore(userId, id, before, size);
        }
        return ResponseEntity.ok(ApiResponse.success(messages));
    }

    @PostMapping("/conversations/{id}/messages")
    @Operation(summary = "Gửi tin nhắn trong cuộc trò chuyện", description = "Hỗ trợ idempotency qua clientMessageId và rate-limit 20 msg/phút.")
    public ResponseEntity<ApiResponse<ChatMessageResponse>> sendMessage(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody SendMessageRequest request
    ) {
        Long userId = extractUserId(authentication);
        ChatMessageResponse message = chatService.sendMessage(userId, id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(message));
    }

    @PostMapping("/conversations/{id}/read")
    @Operation(summary = "Đánh dấu đã đọc tới tin nhắn chỉ định")
    public ResponseEntity<ApiResponse<Void>> markRead(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody MarkReadRequest request
    ) {
        Long userId = extractUserId(authentication);
        chatService.markRead(userId, id, request.getLastReadMessageId());
        return ResponseEntity.ok(ApiResponse.success("Đánh dấu đã đọc thành công"));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Tải tệp đính kèm cho chat", description = "Nhận multipart field `file`: ảnh, PDF, Word, Excel, PowerPoint, MP4 hoặc MP3 (tối đa 25MB). Trả về URL và metadata.")
    public ResponseEntity<ApiResponse<ChatAttachmentResponse>> uploadAttachment(
            Authentication authentication,
            @RequestPart("file") MultipartFile file
    ) {
        Long userId = extractUserId(authentication);
        ChatAttachmentResponse response = chatAttachmentService.upload(file, userId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Tổng số tin nhắn chưa đọc của người dùng hiện tại")
    public ResponseEntity<ApiResponse<ChatUnreadCountResponse>> getUnreadCount(Authentication authentication) {
        Long userId = extractUserId(authentication);
        ChatUnreadCountResponse response = chatService.getTotalUnreadCount(userId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    private Long extractUserId(Authentication authentication) {
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            Number id = jwt.getClaim("userId");
            if (id != null) {
                return id.longValue();
            }
            try {
                return Long.parseLong(jwt.getSubject());
            } catch (NumberFormatException ignored) {
            }
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found: " + authentication.getName()))
                .getId();
    }
}

