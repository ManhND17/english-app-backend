package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.entity.tutor.TutorConversation;
import com.example.english_app.entity.tutor.TutorMessage;
import com.example.english_app.repository.tutor.TutorConversationRepository;
import com.example.english_app.repository.tutor.TutorMessageRepository;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Folds turns older than the recent history into ai_conversation.summary once a conversation grows (design §4.8). */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationSummarizer {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    private final TutorConversationRepository conversations;
    private final TutorMessageRepository messages;
    private final TutorLlmClient llm;
    private final TutorPromptBuilder prompts;
    private final TutorProperties properties;
    private final TransactionTemplate transactions;

    void summarizeIfLong(long conversationId) {
        try {
            TutorConversation conversation = conversations.findById(conversationId).orElse(null);
            if (conversation == null) {
                return;
            }
            int keep = properties.getHistoryTurns() * 2;
            long after = conversation.getSummarizedUntilId() == null ? 0 : conversation.getSummarizedUntilId();
            if (messages.countByConversationIdAndIdGreaterThan(conversationId, after) <= keep * 2L) {
                return;
            }
            List<TutorMessage> recent = messages.findByConversationIdOrderByIdDesc(conversationId,
                    PageRequest.of(0, keep));
            if (recent.size() < keep) {
                return;
            }
            long firstKept = recent.getLast().getId();
            List<TutorMessage> older = messages.findBetween(conversationId, after, firstKept).stream()
                    .filter(message -> message.getStatus() != TutorMessageStatus.STREAMING)
                    .filter(message -> !message.getContent().isBlank())
                    .toList();
            if (older.isEmpty()) {
                return;
            }
            String summary = llm.generate(prompts.conversationSummary(conversation.getSummary(), older), TIMEOUT)
                    .text().strip();
            long until = older.getLast().getId();
            transactions.executeWithoutResult(status -> conversations.saveSummary(conversationId, summary, until));
        } catch (Exception e) {
            log.warn("Conversation summary failed: conversationId={}", conversationId, e);
        }
    }
}
