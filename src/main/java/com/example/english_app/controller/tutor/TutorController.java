package com.example.english_app.controller.tutor;

import com.example.english_app.dto.request.tutor.TutorCreateConversationRequest;
import com.example.english_app.dto.request.tutor.TutorSendMessageRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.tutor.TutorConfigResponse;
import com.example.english_app.dto.response.tutor.TutorConversationResponse;
import com.example.english_app.dto.response.tutor.TutorDocumentResponse;
import com.example.english_app.dto.response.tutor.TutorMessageResponse;
import com.example.english_app.dto.response.tutor.TutorSendMessageResponse;
import com.example.english_app.service.tutor.TutorAccess;
import com.example.english_app.service.tutor.TutorChatService;
import com.example.english_app.service.tutor.TutorDocumentService;
import com.example.english_app.service.tutor.TutorGuard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** AI tutor chatbox for every role and plan (spec D1–D3); answers arrive as tutor.* realtime events. */
@RestController
@RequestMapping("/api/v1/tutor")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'ADMIN')")
@Tag(name = "AI Tutor", description = "Gia sư AI: hỏi đáp tiếng Anh, tóm tắt và hỏi về tài liệu khóa học hoặc file gửi vào")
public class TutorController {

    private final TutorChatService chat;
    private final TutorDocumentService documents;
    private final TutorAccess access;
    private final TutorGuard guard;

    @Operation(summary = "Giới hạn và trạng thái bật/tắt của gia sư",
            description = "Gọi khi mở màn gia sư. Vẫn trả 200 khi gia sư đang tắt (enabled=false), trong khi mọi API "
                    + "gia sư khác trả 503 mã 9512.")
    @GetMapping("/config")
    public ResponseEntity<ApiResponse<TutorConfigResponse>> config() {
        return ResponseEntity.ok(ApiResponse.success(guard.config(access.current())));
    }

    @Operation(summary = "Tạo hội thoại",
            description = "Trả 201. Bỏ trống body hoặc materialId để hỏi tự do; có materialId thì hội thoại gắn với "
                    + "tài liệu khóa học đó (phải có quyền xem khóa học). Lỗi: 9505 không có tài liệu hoặc không có "
                    + "quyền.")
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/conversations")
    public ResponseEntity<ApiResponse<TutorConversationResponse>> createConversation(
            @Valid @RequestBody(required = false) TutorCreateConversationRequest request) {
        Long materialId = request == null ? null : request.getMaterialId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(chat.create(access.current(), materialId)));
    }

    @Operation(summary = "Danh sách hội thoại của tôi",
            description = "Mới hoạt động nhất trước; size tối đa 50. attachments là null ở danh sách, xem ở chi tiết.")
    @GetMapping("/conversations")
    public ResponseEntity<ApiResponse<PageResponse<TutorConversationResponse>>> listConversations(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(chat.list(access.current(), page, size)));
    }

    @Operation(summary = "Chi tiết hội thoại", description = "Gồm tài liệu gắn kèm và các file đính kèm.")
    @GetMapping("/conversations/{conversationId}")
    public ResponseEntity<ApiResponse<TutorConversationResponse>> getConversation(@PathVariable Long conversationId) {
        return ResponseEntity.ok(ApiResponse.success(chat.get(access.current(), conversationId)));
    }

    @Operation(summary = "Lịch sử tin nhắn",
            description = "Cũ trước, mới sau; size tối đa 50. Gửi beforeId = id nhỏ nhất đã có để tải các tin cũ hơn. "
                    + "Câu trả lời đang STREAMING trả phần đã lưu; bản cuối đến qua sự kiện tutor.done.")
    @GetMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<ApiResponse<List<TutorMessageResponse>>> getMessages(
            @PathVariable Long conversationId,
            @RequestParam(required = false) Long beforeId,
            @RequestParam(defaultValue = "30") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                chat.messages(access.current(), conversationId, beforeId, size)));
    }

    @Operation(summary = "Gửi câu hỏi hoặc yêu cầu tóm tắt",
            description = "Trả 202 ngay với id câu hỏi và id câu trả lời; câu trả lời đến dần qua sự kiện realtime "
                    + "tutor.delta, tutor.citations, tutor.actions rồi đúng một sự kiện kết thúc tutor.done hoặc "
                    + "tutor.error. Gửi lại cùng clientMessageId thì nhận lại đúng hai id cũ (status là trạng thái "
                    + "hiện tại). Lỗi: 9500 không có hội thoại, 9501 câu hỏi quá dài, 9502 đang trả lời câu trước, "
                    + "9503 quá tải, 9505/9506 tài liệu không có hoặc chưa xử lý xong, 9513 hết lượt trong ngày.")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PostMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<ApiResponse<TutorSendMessageResponse>> sendMessage(
            @PathVariable Long conversationId,
            @Valid @RequestBody TutorSendMessageRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.success(chat.send(access.current(), conversationId, request)));
    }

    @Operation(summary = "Một tin nhắn",
            description = "Dùng để đối chiếu khi mất sự kiện realtime, vd chờ quá lâu không thấy tutor.done. Lỗi: "
                    + "9511 không có tin hoặc không phải của tôi.")
    @GetMapping("/messages/{messageId}")
    public ResponseEntity<ApiResponse<TutorMessageResponse>> getMessage(@PathVariable Long messageId) {
        return ResponseEntity.ok(ApiResponse.success(chat.message(access.current(), messageId)));
    }

    @Operation(summary = "Dừng câu trả lời đang viết",
            description = "Phần đã viết được lưu với trạng thái CANCELLED và đến qua tutor.done. Gọi lại khi câu trả "
                    + "lời đã xong thì không có tác dụng.")
    @PostMapping("/messages/{messageId}/cancel")
    public ResponseEntity<ApiResponse<Void>> cancelMessage(@PathVariable Long messageId) {
        chat.cancel(access.current(), messageId);
        return ResponseEntity.ok(ApiResponse.success("Đã yêu cầu dừng"));
    }

    @Operation(summary = "Xóa hội thoại", description = "Xóa cả tin nhắn và file đính kèm của hội thoại.")
    @DeleteMapping("/conversations/{conversationId}")
    public ResponseEntity<ApiResponse<Void>> deleteConversation(@PathVariable Long conversationId) {
        chat.delete(access.current(), conversationId);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa hội thoại"));
    }

    @Operation(summary = "Đính kèm file vào hội thoại",
            description = "PDF, DOCX, PPTX hoặc TXT, tối đa 10 MB, tối đa 3 file mỗi hội thoại; chỉ người gửi dùng "
                    + "được, tự xóa sau 7 ngày. Trả 202; trạng thái đọc file đến qua sự kiện tutor.document. Lỗi: "
                    + "9508 sai loại file, 9509 quá dung lượng, 9510 đủ số file.")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PostMapping(value = "/conversations/{conversationId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<TutorDocumentResponse>> uploadAttachment(
            @PathVariable Long conversationId,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.success(chat.upload(access.current(), conversationId, file)));
    }

    @Operation(summary = "Trạng thái tài liệu", description = "Tài liệu khóa học hoặc file đính kèm mà tôi có quyền xem.")
    @GetMapping("/documents/{documentId}")
    public ResponseEntity<ApiResponse<TutorDocumentResponse>> getDocument(@PathVariable Long documentId) {
        return ResponseEntity.ok(ApiResponse.success(documents.get(access.current(), documentId)));
    }
}
