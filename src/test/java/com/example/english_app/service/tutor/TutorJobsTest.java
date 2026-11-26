package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.entity.enums.TutorMessageStatus;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.tutor.TutorMessageRepository;
import com.example.english_app.repository.tutor.TutorMessageRepository.StaleAnswer;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TutorJobsTest {

    private final TutorMessageRepository messages = mock(TutorMessageRepository.class);
    private final TutorEvents events = mock(TutorEvents.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final TutorJobs jobs = new TutorJobs(mock(KnowledgeIndexer.class), mock(TutorDocumentService.class),
            mock(DocumentProcessor.class), messages, new TutorProperties(), events, transactions);

    @Test
    @SuppressWarnings("unchecked")
    void aStaleAnswerIsFailedAndItsAskerIsToldAfterTheCommit() {
        when(transactions.execute(any())).thenAnswer(call -> ((TransactionCallback<Object>) call.getArgument(0))
                .doInTransaction(null));
        when(messages.lockStale(any())).thenReturn(List.of(stale(987L, 55L, 5L, "Present perfect dùng")));

        assertThat(jobs.failStaleAnswers()).isEqualTo(1);

        var order = inOrder(transactions, messages, events);
        order.verify(messages).markFailed(eq(List.of(987L)), eq(TutorMessageStatus.FAILED), any());
        order.verify(events).error(new TutorEvents.Target(5L, 55L, 987L), ErrorCode.TUTOR_AI_UNAVAILABLE,
                "Present perfect dùng");
    }

    @Test
    @SuppressWarnings("unchecked")
    void nothingIsWrittenWhenNoAnswerIsStale() {
        when(transactions.execute(any())).thenAnswer(call -> ((TransactionCallback<Object>) call.getArgument(0))
                .doInTransaction(null));
        when(messages.lockStale(any())).thenReturn(List.of());

        assertThat(jobs.failStaleAnswers()).isZero();
        verify(messages, never()).markFailed(any(), any(), any());
    }

    private static StaleAnswer stale(long id, long conversationId, long userId, String content) {
        return new StaleAnswer() {
            @Override
            public Long getId() {
                return id;
            }

            @Override
            public Long getConversationId() {
                return conversationId;
            }

            @Override
            public Long getUserId() {
                return userId;
            }

            @Override
            public String getContent() {
                return content;
            }
        };
    }
}
