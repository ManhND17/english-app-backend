package com.example.english_app.scheduler;

import com.example.english_app.entity.user.AccountDeletionRequest;
import com.example.english_app.service.subscription.googleplay.StoreRenewalCanceller;
import com.example.english_app.service.user.AccountDataPurgeService;
import com.example.english_app.service.user.AccountDeletionJobService;
import com.example.english_app.service.user.AccountDeletionWakeupEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Component
@Slf4j
public class AccountDeletionScheduler {

    private final AccountDeletionJobService jobService;
    private final AccountDataPurgeService purgeService;
    private final StoreRenewalCanceller renewalCanceller;
    private final ScheduledExecutorService wakeupExecutor;
    private final int maxJobsPerPoll;

    public AccountDeletionScheduler(
            AccountDeletionJobService jobService,
            AccountDataPurgeService purgeService,
            StoreRenewalCanceller renewalCanceller,
            @Qualifier("accountDeletionWakeupExecutor") ScheduledExecutorService wakeupExecutor,
            @Value("${account.deletion.max-jobs-per-poll:10}") int maxJobsPerPoll) {
        this.jobService = jobService;
        this.purgeService = purgeService;
        this.renewalCanceller = renewalCanceller;
        this.wakeupExecutor = wakeupExecutor;
        this.maxJobsPerPoll = maxJobsPerPoll;
    }

    @Scheduled(fixedDelayString = "${account.deletion.poll-ms:5000}")
    public void purgeScheduledAccounts() {
        for (int index = 0; index < maxJobsPerPoll; index++) {
            List<AccountDeletionRequest> claimed = jobService.claimBatch(1);
            if (claimed.isEmpty()) {
                return;
            }

            AccountDeletionRequest request = claimed.getFirst();
            try {
                // First, outside the purge transaction: Google must stop charging before the account goes.
                renewalCanceller.cancelRenewals(request.getUserId());
                purgeService.purge(request.getUserId());
                jobService.markCompleted(request);
            } catch (Exception exception) {
                log.error("Account deletion failed: requestId={}, userId={}, attempt={}",
                        request.getId(), request.getUserId(), request.getAttemptCount(), exception);
                jobService.markFailed(request, exception);
            }
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void triggerOnCommittedRequest(AccountDeletionWakeupEvent event) {
        long delayMs = Math.max(0L,
                Duration.between(LocalDateTime.now(), event.availableAt()).toMillis());
        if (delayMs == 0L) {
            runWorkerSafely();
            return;
        }

        try {
            wakeupExecutor.schedule(this::runWorkerSafely, delayMs, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException exception) {
            log.debug("Account-deletion wake-up rejected during shutdown; polling will recover it");
        }
    }

    private void runWorkerSafely() {
        try {
            purgeScheduledAccounts();
        } catch (RuntimeException exception) {
            log.error("Cannot dispatch pending account deletions; polling will retry", exception);
        }
    }
}
