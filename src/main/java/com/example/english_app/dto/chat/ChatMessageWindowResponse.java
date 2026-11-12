package com.example.english_app.dto.chat;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Messages around a target message (oldest first), used to jump to a search result or a quoted message. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessageWindowResponse {
    private List<ChatMessageResponse> messages;
    private boolean hasMoreBefore;
    private boolean hasMoreAfter;
}
