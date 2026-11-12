package com.example.english_app.dto.chat;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** What the current user may do in chat, so clients can show, lock or hide the chat screens. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatAccessResponse {
    /** May open the chat screens at all. */
    private boolean canAccess;
    /** May send messages (false = history is read-only). */
    private boolean canSend;
    /** PLAN_REQUIRED when the plan blocks access or sending; null otherwise. */
    private String reason;
}
