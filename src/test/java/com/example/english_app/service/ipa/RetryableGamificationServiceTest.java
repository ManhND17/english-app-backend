package com.example.english_app.service.ipa;

import com.example.english_app.entity.ipa.FailedJob;
import com.example.english_app.event.PronunciationCompletedEvent;
import com.example.english_app.service.gamification.XpLedgerService;
import com.example.english_app.repository.ipa.FailedJobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
@DisplayName("RetryableGamificationService Unit Tests")
class RetryableGamificationServiceTest {

    @Mock private XpLedgerService xpLedgerService;
    @Mock private FailedJobRepository failedJobRepository;

    @InjectMocks
    private RetryableGamificationService gamificationService;

    private PronunciationCompletedEvent event;

    @BeforeEach
    void setUp() {
        event = new PronunciationCompletedEvent(1L, 20, 42L);
    }

    @Test
    void addXp_addsWithOneAtomicStatement() {
        gamificationService.addXp(event);

        verify(xpLedgerService).award(1L, 20);
        verifyNoMoreInteractions(xpLedgerService);
    }

    @Test
    void addXp_ignoresNonPositiveXpReward() {
        gamificationService.addXp(new PronunciationCompletedEvent(1L, 0, 42L));

        verify(xpLedgerService, never()).award(any(), anyInt());
    }

    @Test
    @DisplayName("recover: ghi vào failed_jobs với đúng studentId, xpReward, status=PENDING")
    void recover_writesToDlqWithCorrectData() {
        CannotAcquireLockException lockEx = new CannotAcquireLockException("Lock timeout");
        given(failedJobRepository.save(any(FailedJob.class))).willReturn(mock(FailedJob.class));

        gamificationService.recover(lockEx, event);

        ArgumentCaptor<FailedJob> captor = ArgumentCaptor.forClass(FailedJob.class);
        verify(failedJobRepository).save(captor.capture());

        FailedJob savedJob = captor.getValue();
        assertThat(savedJob.getStudentId()).isEqualTo(1L);
        assertThat(savedJob.getStatus()).isEqualTo("PENDING");
        assertThat(savedJob.getPayloadJson()).contains("\"xpReward\":20");
        assertThat(savedJob.getErrorMessage()).contains("Lock timeout");
    }

    @Test
    @DisplayName("recover: DLQ cũng fail → không throw exception (tránh crash async thread)")
    void recover_dlqAlsoFails_doesNotThrow() {
        given(failedJobRepository.save(any())).willThrow(new RuntimeException("DB down"));

        assertThatCode(() -> gamificationService.recover(new Exception("original"), event))
                .doesNotThrowAnyException();
    }
}
