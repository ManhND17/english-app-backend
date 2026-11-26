package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.dto.request.tutor.TutorMessageContext;
import com.example.english_app.dto.request.tutor.TutorSendMessageRequest;
import com.example.english_app.entity.enums.TutorContextType;
import org.mockito.ArgumentCaptor;
import com.example.english_app.dto.response.tutor.TutorSendMessageResponse;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.enums.TutorMessageRole;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.entity.tutor.TutorConversation;
import com.example.english_app.entity.tutor.TutorMessage;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.tutor.TutorConversationRepository;
import com.example.english_app.repository.tutor.TutorMessageRepository;
import com.example.english_app.service.tutor.port.ExercisePort;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TutorChatServiceTest {

    private static final TutorUser STUDENT = new TutorUser(5, Role.STUDENT);
    private static final String CLIENT_ID = "client-message-1";

    private final TutorConversationRepository conversations = mock(TutorConversationRepository.class);
    private final TutorMessageRepository messages = mock(TutorMessageRepository.class);
    private final TutorOrchestrator orchestrator = mock(TutorOrchestrator.class);
    private final TutorGuard guard = mock(TutorGuard.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final ExercisePort exercises = mock(ExercisePort.class);
    private final TutorChatService service = new TutorChatService(conversations, messages,
            mock(TutorDocumentService.class), orchestrator, guard, transactions, new ObjectMapper(), exercises,
            new TutorMetrics(new SimpleMeterRegistry(), new TutorProperties()));
    private final TutorSendMessageRequest request = new TutorSendMessageRequest();

    @BeforeEach
    void setUp() {
        request.setContent("Khi nào dùng present perfect?");
        request.setClientMessageId(CLIENT_ID);
        when(conversations.findByIdAndUserId(40L, 5L)).thenReturn(Optional.of(conversation(null, null)));
    }

    @Test
    void aRetryArrivingWhileTheFirstCopyHoldsTheLockGetsTheSameMessages() {
        when(messages.findByConversationIdAndClientMessageId(40L, CLIENT_ID))
                .thenReturn(Optional.empty(), Optional.of(message(986L, TutorMessageRole.USER)));
        when(messages.findByConversationIdAndClientMessageId(40L, CLIENT_ID + TutorChatService.ANSWER_SUFFIX))
                .thenReturn(Optional.of(message(987L, TutorMessageRole.ASSISTANT)));
        when(guard.acquire(5L)).thenThrow(ErrorCode.TUTOR_BUSY_ANSWERING.toException());

        TutorSendMessageResponse response = service.send(STUDENT, 40L, request);

        assertThat(response).isEqualTo(new TutorSendMessageResponse(986L, 987L, TutorMessageStatus.STREAMING));
        verify(guard, never()).countQuestion(anyLong(), any());
        verifyNoInteractions(orchestrator);
    }

    @Test
    void aConversationWhoseMaterialWasDeletedTakesNoNewQuestion() {
        when(conversations.findByIdAndUserId(40L, 5L)).thenReturn(Optional.of(conversation(null, "Unit 3.pdf")));

        assertThatThrownBy(() -> service.send(STUDENT, 40L, request))
                .isInstanceOfSatisfying(AppException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TUTOR_DOCUMENT_NOT_FOUND);
                    assertThat(e.getMessage()).isEqualTo(TutorChatService.DOCUMENT_REMOVED);
                });
        verifyNoInteractions(guard);
    }

    @Test
    void aQuestionThatCouldNotBeStoredIsGivenBack() {
        when(messages.findByConversationIdAndClientMessageId(40L, CLIENT_ID)).thenReturn(Optional.empty());
        TutorGuard.Slot slot = new TutorGuard.Slot(5L, "token");
        when(guard.acquire(5L)).thenReturn(slot);
        when(transactions.execute(any())).thenThrow(new IllegalStateException("database down"));

        assertThatThrownBy(() -> service.send(STUDENT, 40L, request)).isInstanceOf(IllegalStateException.class);
        verify(guard).release(slot);
        verify(guard).refundQuestion(5L);
    }

    @Test
    void aResultScreenQuestionNeedsTheStudentsOwnSubmittedAttempt() {
        request.setContext(context(812L, 4410L));
        when(exercises.submittedItem(5L, 812L, 4410L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.send(STUDENT, 40L, request))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TUTOR_CONTEXT_NOT_FOUND));
        verify(guard, never()).acquire(anyLong());
    }

    @Test
    void teachersHaveNoResultScreenToAskFrom() {
        when(conversations.findByIdAndUserId(40L, 6L)).thenReturn(Optional.of(conversation(null, null)));
        request.setContext(context(812L, 4410L));

        assertThatThrownBy(() -> service.send(new TutorUser(6, Role.TEACHER), 40L, request))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TUTOR_CONTEXT_NOT_FOUND));
        verifyNoInteractions(exercises);
    }

    @Test
    void theItemReadFromTheDatabaseGoesToTheAnswer() {
        ExercisePort.ResultItem item = new ExercisePort.ResultItem(345, "Since and for", null, "I ___ here.",
                "am living", "have lived", false, "Since + mốc thời gian.");
        request.setContext(context(812L, 4410L));
        when(exercises.submittedItem(5L, 812L, 4410L)).thenReturn(Optional.of(item));
        when(messages.findByConversationIdAndClientMessageId(40L, CLIENT_ID)).thenReturn(Optional.empty());
        when(guard.acquire(5L)).thenReturn(new TutorGuard.Slot(5L, "token"));
        when(transactions.execute(any())).thenReturn(new TutorMessage[] {message(986L, TutorMessageRole.USER),
                message(987L, TutorMessageRole.ASSISTANT)});

        service.send(STUDENT, 40L, request);

        ArgumentCaptor<TutorOrchestrator.Job> job = ArgumentCaptor.forClass(TutorOrchestrator.Job.class);
        verify(orchestrator).start(job.capture());
        assertThat(job.getValue().resultItem()).isEqualTo(item);
    }

    private static TutorMessageContext context(long attemptId, long itemId) {
        TutorMessageContext context = new TutorMessageContext();
        context.setType(TutorContextType.EXERCISE_RESULT);
        context.setAttemptId(attemptId);
        context.setItemId(itemId);
        return context;
    }

    @Test
    void theRemovedFlagNeedsATitleWithoutADocument() {
        assertThat(TutorChatService.documentRemoved(conversation(null, "Unit 3.pdf"))).isTrue();
        assertThat(TutorChatService.documentRemoved(conversation(9L, "Unit 3.pdf"))).isFalse();
        assertThat(TutorChatService.documentRemoved(conversation(null, null))).isFalse();
    }

    private static TutorConversation conversation(Long documentId, String documentTitle) {
        return TutorConversation.builder().id(40L).userId(5L).documentId(documentId).documentTitle(documentTitle)
                .build();
    }

    private static TutorMessage message(long id, TutorMessageRole role) {
        return TutorMessage.builder().id(id).conversationId(40L).role(role).content("")
                .status(TutorMessageStatus.STREAMING).build();
    }
}
