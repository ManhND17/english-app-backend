package com.example.english_app.service.tutor;

import com.example.english_app.config.TutorProperties;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.tutor.KbChunkStore;
import com.example.english_app.repository.tutor.TutorDocumentRepository;
import com.example.english_app.service.tutor.port.MaterialContentPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class DocumentProcessorTest {

    private final TutorProperties properties = new TutorProperties();
    private final DocumentProcessor processor = new DocumentProcessor(mock(TutorDocumentRepository.class),
            mock(KbChunkStore.class), mock(EmbeddingClient.class), mock(TextExtractor.class),
            mock(MaterialContentPort.class), mock(TutorEvents.class), properties, mock(TransactionTemplate.class));

    @AfterEach
    void tearDown() {
        processor.close();
    }

    @Test
    void uploadsWaitingInMemoryAreBoundedAndFreedOnRelease() {
        properties.getAttachment().setMaxPendingBytes(100);
        processor.reserve(60);

        assertThatThrownBy(() -> processor.reserve(50))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TUTOR_OVERLOADED));

        processor.release(60);
        assertThatCode(() -> processor.reserve(50)).doesNotThrowAnyException();
    }

    @Test
    void anAttachmentEnqueuedWhileTheWorkerIsOffGivesItsRoomBack() {
        properties.getAttachment().setMaxPendingBytes(100);
        processor.reserve(80);

        processor.enqueueAttachment(1L, new byte[80]);

        assertThatCode(() -> processor.reserve(80)).doesNotThrowAnyException();
    }
}
