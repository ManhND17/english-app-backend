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
import com.example.english_app.service.chat.ChatGroupService;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@Tag(name = "Chat", description = "Chat 1-1 và nhóm: tin nhắn, đính kèm, trả lời, sửa, thu hồi, tìm kiếm")
@PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'ADMIN')")
public class ChatController {

    private final ChatService chatService;
    private final ChatGroupService chatGroupService;
    private final ChatAttachmentService chatAttachmentService;
    private final UserRepository userRepository;

    @GetMapping("/access")
    @Operation(summary = "Quyền chat của người dùng hiện tại", description = "Học viên chưa từng có Pro Max: không có chat; "
            + "đã hết hạn Pro Max: chỉ xem lịch sử; đang có Pro Max, giáo viên, quản trị viên: đầy đủ.")
    public ResponseEntity<ApiResponse<ChatAccessResponse>> getAccess(Authentication authentication) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(chatService.getAccess(userId)));
    }

    @GetMapping("/conversations/{id}")
    @Operation(summary = "Chi tiết cuộc trò chuyện", description = "Gồm danh sách thành viên và con trỏ đã đọc của từng người.")
    public ResponseEntity<ApiResponse<ChatConversationResponse>> getConversation(
            Authentication authentication,
            @PathVariable Long id
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(chatService.getConversation(userId, id)));
    }

    @DeleteMapping("/conversations/{id}")
    @Operation(summary = "Xóa đoạn chat (phía mình)", description = "Ẩn toàn bộ tin nhắn hiện có với người dùng hiện tại; "
            + "người khác vẫn xem được. Hội thoại hiện lại khi có tin nhắn mới.")
    public ResponseEntity<ApiResponse<Void>> clearConversation(
            Authentication authentication,
            @PathVariable Long id
    ) {
        Long userId = extractUserId(authentication);
        chatService.clearConversation(userId, id);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa đoạn chat"));
    }

    @GetMapping("/conversations/{id}/messages/search")
    @Operation(summary = "Tìm tin nhắn theo từ khóa", description = "Tìm trong nội dung và tên tệp đính kèm, mới nhất trước.")
    public ResponseEntity<ApiResponse<List<ChatMessageResponse>>> searchMessages(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam("q") String query,
            @RequestParam(defaultValue = "30") int size
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(chatService.searchMessages(userId, id, query, size)));
    }

    @GetMapping("/conversations/{id}/messages/around")
    @Operation(summary = "Tin nhắn quanh một tin", description = "Dùng để nhảy tới kết quả tìm kiếm hoặc tin được trả lời.")
    public ResponseEntity<ApiResponse<ChatMessageWindowResponse>> getMessagesAround(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam Long messageId,
            @RequestParam(defaultValue = "20") int size
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(chatService.getMessagesAround(userId, id, messageId, size)));
    }

    @PatchMapping("/messages/{messageId}")
    @Operation(summary = "Sửa tin nhắn", description = "Chỉ người gửi được sửa nội dung tin nhắn của mình.")
    public ResponseEntity<ApiResponse<ChatMessageResponse>> editMessage(
            Authentication authentication,
            @PathVariable Long messageId,
            @Valid @RequestBody EditMessageRequest request
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(chatService.editMessage(userId, messageId, request.getContent())));
    }

    @DeleteMapping("/messages/{messageId}")
    @Operation(summary = "Thu hồi tin nhắn", description = "Người gửi thu hồi tin nhắn với mọi người.")
    public ResponseEntity<ApiResponse<ChatMessageResponse>> recallMessage(
            Authentication authentication,
            @PathVariable Long messageId
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(chatService.recallMessage(userId, messageId)));
    }

    @PostMapping("/groups")
    @Operation(summary = "Tạo nhóm chat", description = "Giáo viên hoặc quản trị viên tạo nhóm, cần ít nhất 2 thành viên khác.")
    public ResponseEntity<ApiResponse<ChatConversationResponse>> createGroup(
            Authentication authentication,
            @Valid @RequestBody CreateGroupRequest request
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(chatGroupService.createGroup(userId, request)));
    }

    @PatchMapping("/groups/{id}")
    @Operation(summary = "Đổi tên nhóm", description = "Chỉ quản trị viên nhóm.")
    public ResponseEntity<ApiResponse<ChatConversationResponse>> renameGroup(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody RenameGroupRequest request
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(chatGroupService.renameGroup(userId, id, request.getName())));
    }

    @PatchMapping("/groups/{id}/avatar")
    @Operation(summary = "Đổi ảnh nhóm",
            description = "Chỉ quản trị viên nhóm. `avatarUrl` là URL do chính người gọi tải lên qua `POST /upload-image`; "
                    + "để trống để xóa ảnh nhóm.")
    public ResponseEntity<ApiResponse<ChatConversationResponse>> updateGroupAvatar(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody UpdateGroupAvatarRequest request
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(
                chatGroupService.updateAvatar(userId, id, request.getAvatarUrl())));
    }

    @PostMapping("/groups/{id}/members")
    @Operation(summary = "Thêm thành viên vào nhóm", description = "Chỉ quản trị viên nhóm.")
    public ResponseEntity<ApiResponse<ChatConversationResponse>> addMembers(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody AddMembersRequest request
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success(chatGroupService.addMembers(userId, id, request.getMemberIds())));
    }

    @DeleteMapping("/groups/{id}/members/{memberId}")
    @Operation(summary = "Xóa thành viên hoặc rời nhóm", description = "Quản trị viên xóa thành viên; memberId là chính mình thì rời nhóm.")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            Authentication authentication,
            @PathVariable Long id,
            @PathVariable Long memberId
    ) {
        Long userId = extractUserId(authentication);
        chatGroupService.removeMember(userId, id, memberId);
        return ResponseEntity.ok(ApiResponse.success("Đã cập nhật thành viên nhóm"));
    }

    @GetMapping("/contacts")
    @Operation(summary = "Danh sách danh bạ có thể chat", description = "Học viên: giáo viên các khóa học đang học và quản trị viên; "
            + "giáo viên: học viên các khóa học mình dạy và quản trị viên; quản trị viên: giáo viên và học viên Pro Max. "
            + "canChat cho biết có nhắn được không (học viên cần Pro Max).")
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

