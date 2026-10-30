package com.example.english_app.service.assessment;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Writes a new report's feedback in the background once the report is committed. A separate bean so the call goes
 * through FinalFeedbackService's transactional proxy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FinalFeedbackListener {

    private final FinalFeedbackService feedbackService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReportCreated(FinalFeedbackService.ReportCreated event) {
        try {
            feedbackService.generate(event.assessmentId());
        } catch (RuntimeException e) {
            // The report stays PENDING; opening it writes the feedback then.
            log.warn("Feedback for final report {} failed", event.assessmentId(), e);
        }
    }
}
