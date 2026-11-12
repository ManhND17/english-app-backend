package com.example.english_app.service.chat;

import com.example.english_app.dto.chat.ChatAttachmentResponse;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.integration.CloudinaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Uploads a chat attachment to Cloudinary and classifies it so the client can render it:
 * images, a single video (mp4), audio (mp3) and office/pdf documents are allowed.
 */
@Service
@RequiredArgsConstructor
public class ChatAttachmentService {

    /** 25 MB covers documents and short clips without letting huge files through. */
    static final long MAX_SIZE_BYTES = 25L * 1024 * 1024;

    static final String KIND_IMAGE = "IMAGE";
    static final String KIND_VIDEO = "VIDEO";
    static final String KIND_AUDIO = "AUDIO";
    static final String KIND_FILE = "FILE";

    private static final Set<String> IMAGE_EXT = Set.of("jpg", "jpeg", "png", "gif", "webp", "bmp");
    private static final Set<String> DOC_EXT = Set.of("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx");

    /** Extension -> coarse kind. mp4 is the only video, mp3 the only audio. */
    private static final Map<String, String> KIND_BY_EXT = buildKindMap();

    private final CloudinaryService cloudinaryService;

    public ChatAttachmentResponse upload(MultipartFile file, Long ownerId) {
        if (file == null || file.isEmpty()) {
            throw ErrorCode.CHAT_ATTACHMENT_INVALID.toException();
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new AppException(ErrorCode.CHAT_ATTACHMENT_INVALID, "Tệp đính kèm vượt quá 25MB");
        }

        String originalName = StringUtils.cleanPath(
                file.getOriginalFilename() == null ? "tep-dinh-kem" : file.getOriginalFilename());
        String ext = extension(originalName);
        String kind = KIND_BY_EXT.get(ext);
        if (kind == null) {
            throw new AppException(ErrorCode.CHAT_ATTACHMENT_INVALID,
                    "Định dạng tệp không được hỗ trợ. Chỉ nhận ảnh, PDF, Word, Excel, PowerPoint, MP4, MP3");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new AppException(ErrorCode.CHAT_ATTACHMENT_INVALID, "Không thể đọc tệp đính kèm");
        }

        // Cloudinary: images use "image", audio/video use "video", documents use "raw".
        String resourceType = switch (kind) {
            case KIND_IMAGE -> "image";
            case KIND_VIDEO, KIND_AUDIO -> "video";
            default -> "raw";
        };

        String url = cloudinaryService
                .uploadWithMetadata(bytes, resourceType, "english-app/chat-attachments/chat", originalName, ownerId)
                .url();

        return ChatAttachmentResponse.builder()
                .url(url)
                .name(originalName)
                .type(kind)
                .size(file.getSize())
                .build();
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static Map<String, String> buildKindMap() {
        var map = new java.util.HashMap<String, String>();
        IMAGE_EXT.forEach(e -> map.put(e, KIND_IMAGE));
        DOC_EXT.forEach(e -> map.put(e, KIND_FILE));
        map.put("mp4", KIND_VIDEO);
        map.put("mp3", KIND_AUDIO);
        return Map.copyOf(map);
    }
}
