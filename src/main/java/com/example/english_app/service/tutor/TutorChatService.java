package com.example.english_app.service.tutor;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.request.tutor.TutorMessageContext;
import com.example.english_app.dto.request.tutor.TutorSendMessageRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.tutor.TutorActionResponse;
import com.example.english_app.dto.response.tutor.TutorCitationResponse;
import com.example.english_app.dto.response.tutor.TutorConversationResponse;
import com.example.english_app.dto.response.tutor.TutorDocumentResponse;
import com.example.english_app.dto.response.tutor.TutorMessageResponse;
import com.example.english_app.dto.response.tutor.TutorSendMessageResponse;
import com.example.english_app.entity.enums.TutorDocumentKind;
import com.example.english_app.entity.enums.TutorMessageMode;
import com.example.english_app.entity.enums.TutorMessageRole;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.entity.tutor.TutorConversation;
import com.example.english_app.entity.tutor.TutorDocument;
import com.example.english_app.entity.tutor.TutorMessage;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.tutor.TutorConversationRepository;
import com.example.english_app.repository.tutor.TutorMessageRepository;
import com.example.english_app.service.tutor.port.ExercisePort;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class TutorChatService {

    static final int TITLE_CHARS = 60;
    static final int MAX_PAGE_SIZE = 50;
    /** The answer's client id is the question's plus this suffix, so a retried request finds both messages. */
    static final String ANSWER_SUFFIX = ":a";
    static final String DOCUMENT_REMOVED = "Tài liệu của cuộc trò chuyện này đã bị xóa";

    private final TutorConversationRepository conversations;
    private final TutorMessageRepository messages;
    private final TutorDocumentService documentService;
    private final TutorOrchestrator orchestrator;
    private final TutorGuard guard;
    private final TransactionTemplate transactions;
    private final ObjectMapper objectMapper;
    private final ExercisePort exercises;
    private final TutorMetrics metrics;

    @Transactional
    public TutorConversationResponse create(TutorUser user, Long materialId) {
        TutorDocument document = materialId == null ? null : documentService.materialDocument(user, materialId);
        LocalDateTime now = AppTimeZone.now();
        TutorConversation conversation = conversations.save(TutorConversation.builder()
                .userId(user.id())
                .documentId(document == null ? null : document.getId())
                .documentTitle(document == null ? null : TutorText.shorten(document.getTitle(), 300))
                .title(document == null ? null : TutorText.shorten(document.getTitle(), 120))
                .updatedAt(now)
                .build());
        return toResponse(conversation, document, List.of());
    }

    @Transactional(readOnly = true)
    public PageResponse<TutorConversationResponse> list(TutorUser user, int page, int size) {
        Page<TutorConversation> result = conversations.findByUserIdOrderByUpdatedAtDescIdDesc(user.id(),
                PageRequest.of(Math.max(0, page), Math.clamp(size, 1, MAX_PAGE_SIZE)));
        Map<Long, TutorDocument> bound = documentService.byIds(result.getContent().stream()
                .map(TutorConversation::getDocumentId).filter(Objects::nonNull).toList());
        List<TutorConversationResponse> content = result.getContent().stream()
                .map(conversation -> toResponse(conversation, bound.get(conversation.getDocumentId()), null))
                .toList();
        return PageResponse.of(result, content);
    }

    @Transactional(readOnly = true)
    public TutorConversationResponse get(TutorUser user, long conversationId) {
        TutorConversation conversation = owned(user, conversationId);
        TutorDocument bound = conversation.getDocumentId() == null ? null
                : documentService.byIds(List.of(conversation.getDocumentId())).get(conversation.getDocumentId());
        return toResponse(conversation, bound, documentService.attachments(conversationId));
    }

    /** Oldest first; pass the smallest id received as {@code beforeId} to load earlier messages. */
    @Transactional(readOnly = true)
    public List<TutorMessageResponse> messages(TutorUser user, long conversationId, Long beforeId, int size) {
        owned(user, conversationId);
        PageRequest page = PageRequest.of(0, Math.clamp(size, 1, MAX_PAGE_SIZE));
        List<TutorMessage> newestFirst = beforeId == null
                ? messages.findByConversationIdOrderByIdDesc(conversationId, page)
                : messages.findByConversationIdAndIdLessThanOrderByIdDesc(conversationId, beforeId, page);
        List<TutorMessageResponse> result = new ArrayList<>(newestFirst.stream().map(this::toResponse).toList());
        Collections.reverse(result);
        return result;
    }

    /** One message of mine, e.g. to settle an answer whose final event never arrived. */
    @Transactional(readOnly = true)
    public TutorMessageResponse message(TutorUser user, long messageId) {
        return messages.findOwned(messageId, user.id()).map(this::toResponse)
                .orElseThrow(ErrorCode.TUTOR_MESSAGE_NOT_FOUND::toException);
    }

    @Transactional
    public void delete(TutorUser user, long conversationId) {
        conversations.delete(owned(user, conversationId));
    }

    public void cancel(TutorUser user, long messageId) {
        TutorMessage message = messages.findOwned(messageId, user.id())
                .filter(found -> found.getRole() == TutorMessageRole.ASSISTANT)
                .orElseThrow(ErrorCode.TUTOR_MESSAGE_NOT_FOUND::toException);
        if (message.getStatus() == TutorMessageStatus.STREAMING) {
            guard.requestCancel(messageId);
        }
    }

    public TutorDocumentResponse upload(TutorUser user, long conversationId, MultipartFile file) {
        return documentService.uploadAttachment(user, conversationId, file);
    }

    /**
     * Checks and stores the question with an empty STREAMING answer, then lets the answer be written in the
     * background (design §4.2). Sending the same clientMessageId again returns the same two messages.
     */
    public TutorSendMessageResponse send(TutorUser user, long conversationId, TutorSendMessageRequest request) {
        TutorConversation conversation = owned(user, conversationId);
        if (documentRemoved(conversation)) {
            throw new AppException(ErrorCode.TUTOR_DOCUMENT_NOT_FOUND, DOCUMENT_REMOVED);
        }
        TutorMessageMode mode = request.getMode() == null ? TutorMessageMode.ASK : request.getMode();
        TutorSendMessageResponse repeated = repeated(conversationId, request.getClientMessageId());
        if (repeated != null) {
            return repeated;
        }
        String question = mode == TutorMessageMode.ASK ? question(request) : null;
        ExercisePort.ResultItem resultItem = resultItem(user, mode, request.getContext());
        TutorDocument document = targetDocument(user, conversation, mode, request.getDocumentId());
        if (mode == TutorMessageMode.SUMMARY) {
            question = "Tóm tắt tài liệu «" + document.getTitle() + "»";
        }
        TutorGuard.Slot slot = acquire(user, conversationId, request.getClientMessageId());
        if (slot == null) {
            return repeated(conversationId, request.getClientMessageId());
        }
        long received = System.nanoTime();
        TutorMessage[] saved;
        boolean counted = false;
        try {
            guard.checkRate(user.id());
            guard.countQuestion(user.id(), guard.quota(user));
            counted = true;
            String content = question;
            saved = transactions.execute(status -> store(conversation.getId(), mode, document, content,
                    request.getClientMessageId()));
        } catch (RuntimeException e) {
            guard.release(slot);
            if (counted) {
                guard.refundQuestion(user.id());
            }
            recordRefusal(e);
            TutorSendMessageResponse raced = e instanceof DataIntegrityViolationException
                    ? repeated(conversationId, request.getClientMessageId()) : null;
            if (raced != null) {
                return raced;
            }
            throw e;
        }
        orchestrator.start(new TutorOrchestrator.Job(user, conversation.getId(), saved[0].getId(), saved[1].getId(),
                mode, question, document == null ? null : document.getId(), resultItem, received, slot));
        return new TutorSendMessageResponse(saved[0].getId(), saved[1].getId(), TutorMessageStatus.STREAMING);
    }

    /**
     * @return {@code null} when the user's lock is held by the first copy of this very request (a double tap or a
     *         retry), which has already stored the question
     */
    private TutorGuard.Slot acquire(TutorUser user, long conversationId, String clientMessageId) {
        try {
            return guard.acquire(user.id());
        } catch (AppException e) {
            if (e.getErrorCode() == ErrorCode.TUTOR_BUSY_ANSWERING && repeated(conversationId, clientMessageId) != null) {
                return null;
            }
            recordRefusal(e);
            throw e;
        }
    }

    private void recordRefusal(RuntimeException e) {
        if (e instanceof AppException app) {
            metrics.refused(app.getErrorCode());
        }
    }

    /**
     * The item of a submitted attempt the question is about, read from the database: the app sends only ids, and only
     * the student's own submitted attempt counts.
     */
    private ExercisePort.ResultItem resultItem(TutorUser user, TutorMessageMode mode, TutorMessageContext context) {
        if (context == null) {
            return null;
        }
        if (mode != TutorMessageMode.ASK || !user.student()) {
            throw ErrorCode.TUTOR_CONTEXT_NOT_FOUND.toException();
        }
        return exercises.submittedItem(user.id(), context.getAttemptId(), context.getItemId())
                .orElseThrow(ErrorCode.TUTOR_CONTEXT_NOT_FOUND::toException);
    }

    private TutorMessage[] store(long conversationId, TutorMessageMode mode, TutorDocument document, String question,
            String clientMessageId) {
        TutorConversation conversation = conversations.findById(conversationId)
                .orElseThrow(ErrorCode.TUTOR_CONVERSATION_NOT_FOUND::toException);
        Long documentId = document == null ? null : document.getId();
        TutorMessage asked = messages.save(TutorMessage.builder()
                .conversationId(conversationId)
                .role(TutorMessageRole.USER)
                .mode(mode)
                .documentId(documentId)
                .content(question)
                .status(TutorMessageStatus.COMPLETED)
                .clientMessageId(clientMessageId)
                .build());
        TutorMessage answer = messages.save(TutorMessage.builder()
                .conversationId(conversationId)
                .role(TutorMessageRole.ASSISTANT)
                .mode(mode)
                .documentId(documentId)
                .content("")
                .status(TutorMessageStatus.STREAMING)
                .clientMessageId(clientMessageId + ANSWER_SUFFIX)
                .build());
        if (conversation.getTitle() == null) {
            conversation.setTitle(TutorText.shorten(question, TITLE_CHARS));
        }
        conversation.setUpdatedAt(AppTimeZone.now());
        messages.flush();
        return new TutorMessage[] {asked, answer};
    }

    private TutorSendMessageResponse repeated(long conversationId, String clientMessageId) {
        return messages.findByConversationIdAndClientMessageId(conversationId, clientMessageId)
                .map(asked -> {
                    TutorMessage answer = messages.findByConversationIdAndClientMessageId(conversationId,
                            clientMessageId + ANSWER_SUFFIX).orElse(null);
                    return new TutorSendMessageResponse(asked.getId(), answer == null ? null : answer.getId(),
                            answer == null ? TutorMessageStatus.FAILED : answer.getStatus());
                })
                .orElse(null);
    }

    private String question(TutorSendMessageRequest request) {
        String content = request.getContent() == null ? "" : request.getContent().strip();
        if (content.isEmpty()) {
            throw new AppException(ErrorCode.VALIDATION_FAILED, "Vui lòng nhập câu hỏi");
        }
        guard.checkLength(content);
        return content;
    }

    /**
     * The document an answer must use, with access and readiness checked again on every message: a student who left
     * the course loses access at once.
     */
    private TutorDocument targetDocument(TutorUser user, TutorConversation conversation, TutorMessageMode mode,
            Long requestedId) {
        if (mode == TutorMessageMode.SUMMARY) {
            Long id = requestedId != null ? requestedId : conversation.getDocumentId();
            if (id == null) {
                throw ErrorCode.TUTOR_DOCUMENT_NOT_FOUND.toException();
            }
            TutorDocument document = documentService.requireReadable(user, id);
            boolean belongs = id.equals(conversation.getDocumentId())
                    || (document.getKind() == TutorDocumentKind.ATTACHMENT
                            && conversation.getId().equals(document.getConversationId()))
                    || document.getKind() == TutorDocumentKind.MATERIAL;
            if (!belongs) {
                throw ErrorCode.TUTOR_DOCUMENT_NOT_FOUND.toException();
            }
            TutorDocumentService.requireReady(document);
            return document;
        }
        if (conversation.getDocumentId() == null) {
            return null;
        }
        TutorDocument document = documentService.requireReadable(user, conversation.getDocumentId());
        TutorDocumentService.requireReady(document);
        return document;
    }

    /** The material was deleted: answering now would quietly turn it into a free conversation. */
    static boolean documentRemoved(TutorConversation conversation) {
        return conversation.getDocumentTitle() != null && conversation.getDocumentId() == null;
    }

    private TutorConversation owned(TutorUser user, long conversationId) {
        return conversations.findByIdAndUserId(conversationId, user.id())
                .orElseThrow(ErrorCode.TUTOR_CONVERSATION_NOT_FOUND::toException);
    }

    private TutorConversationResponse toResponse(TutorConversation conversation, TutorDocument document,
            List<TutorDocument> attachments) {
        return TutorConversationResponse.builder()
                .id(conversation.getId())
                .title(conversation.getTitle())
                .document(document == null ? null : documentService.toResponse(document))
                .documentRemoved(documentRemoved(conversation))
                .attachments(attachments == null ? null
                        : attachments.stream().map(documentService::toResponse).toList())
                .createdAt(conversation.getCreatedAt())
                .updatedAt(conversation.getUpdatedAt())
                .build();
    }

    private TutorMessageResponse toResponse(TutorMessage message) {
        return TutorMessageResponse.builder()
                .id(message.getId())
                .conversationId(message.getConversationId())
                .role(message.getRole())
                .mode(message.getMode())
                .documentId(message.getDocumentId())
                .content(message.getContent())
                .citations(TutorCitationResponse.list(message.getCitations(), objectMapper))
                .actions(TutorActionResponse.list(message.getActions(), objectMapper))
                .status(message.getStatus())
                .createdAt(message.getCreatedAt())
                .build();
    }
}
