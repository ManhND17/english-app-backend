package com.example.english_app.service.chat;

/** Short labels standing in for a message that has no text of its own. */
final class ChatPreviewText {

    static final String RECALLED = "Tin nhắn đã bị thu hồi";

    private ChatPreviewText() {
    }

    static String forAttachment(String attachmentType) {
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
