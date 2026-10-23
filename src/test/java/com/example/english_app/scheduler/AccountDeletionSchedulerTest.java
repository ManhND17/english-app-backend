package com.example.english_app.scheduler;

import com.example.english_app.entity.enums.AccountDeletionStatus;
import com.example.english_app.entity.user.AccountDeletionRequest;
import com.example.english_app.service.subscription.googleplay.StoreRenewalCanceller;
import com.example.english_app.service.user.AccountDataPurgeService;
import com.example.english_app.service.user.AccountDeletionJobService;
import com.example.english_app.service.user.AccountDeletionWakeupEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountDeletionSchedulerTest {

    @Mock private AccountDeletionJobService jobService;
    @Mock private AccountDataPurgeService purgeService;
    @Mock private StoreRenewalCanceller renewalCanceller;
    @Mock private ScheduledExecutorService wakeupExecutor;

    private AccountDeletionScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new AccountDeletionScheduler(jobService, purgeService, renewalCanceller, wakeupExecutor, 10);
    }

    @Test
    void committedAvailableRequestRunsWithoutWaitingForPoll() {
        AccountDeletionRequest request = request();
        when(jobService.claimBatch(1)).thenReturn(List.of(request), List.of());

        scheduler.triggerOnCommittedRequest(
                new AccountDeletionWakeupEvent(LocalDateTime.now().minusSeconds(1)));

        InOrder order = inOrder(renewalCanceller, purgeService);
        order.verify(renewalCanceller).cancelRenewals(42L);
        order.verify(purgeService).purge(42L);
        verify(jobService).markCompleted(request);
        verifyNoInteractions(wakeupExecutor);
    }

    @Test
    void googlePlayUnreachableKeepsTheAccountAndRetriesLater() {
        AccountDeletionRequest request = request();
        AppException unavailable = new AppException(ErrorCode.IAP_STORE_UNAVAILABLE);
        when(jobService.claimBatch(1)).thenReturn(List.of(request), List.of());
        org.mockito.Mockito.doThrow(unavailable).when(renewalCanceller).cancelRenewals(42L);

        scheduler.purgeScheduledAccounts();

        verify(purgeService, never()).purge(42L);
        verify(jobService).markFailed(request, unavailable);
    }

    @Test
    void futureRequestSchedulesWakeupAtAvailabilityTime() {
        LocalDateTime availableAt = LocalDateTime.now().plusSeconds(30);

        scheduler.triggerOnCommittedRequest(new AccountDeletionWakeupEvent(availableAt));

        ArgumentCaptor<Runnable> taskCaptor = ArgumentCaptor.forClass(Runnable.class);
        ArgumentCaptor<Long> delayCaptor = ArgumentCaptor.forClass(Long.class);
        verify(wakeupExecutor).schedule(taskCaptor.capture(), delayCaptor.capture(), eq(TimeUnit.MILLISECONDS));
        assertThat(delayCaptor.getValue()).isBetween(28_000L, 30_000L);
        verifyNoInteractions(jobService);

        when(jobService.claimBatch(1)).thenReturn(List.of());
        taskCaptor.getValue().run();
        verify(jobService).claimBatch(1);
    }

    @Test
    void purgeFailureReturnsRequestToDurableRetryFlow() {
        AccountDeletionRequest request = request();
        IllegalStateException failure = new IllegalStateException("database unavailable");
        when(jobService.claimBatch(1)).thenReturn(List.of(request), List.of());
        org.mockito.Mockito.doThrow(failure).when(purgeService).purge(42L);

        scheduler.purgeScheduledAccounts();

        verify(jobService).markFailed(request, failure);
    }

    private AccountDeletionRequest request() {
        return AccountDeletionRequest.builder()
                .id(7L)
                .userId(42L)
                .status(AccountDeletionStatus.PROCESSING)
                .attemptCount(1)
                .availableAt(LocalDateTime.now())
                .build();
    }
}
