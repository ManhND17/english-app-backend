package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.admin.AdminSystemHealthResponse;
import com.example.english_app.dto.response.admin.AdminSystemHealthResponse.Push;
import com.example.english_app.dto.response.admin.AdminSystemHealthResponse.Queue;
import com.example.english_app.entity.enums.HealthStatus;
import com.example.english_app.entity.enums.SystemQueue;
import com.example.english_app.repository.admin.AdminHealthStore;
import com.example.english_app.repository.admin.AdminHealthStore.PushCounts;
import com.example.english_app.repository.admin.AdminHealthStore.QueueCounts;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminHealthServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 24, 10, 0);

    private final AdminHealthStore store = mock(AdminHealthStore.class);
    private final AdminHealthService service = new AdminHealthService(store, new AdminDashboardProperties(),
            Clock.fixed(ZonedDateTime.of(NOW, AppTimeZone.ZONE).toInstant(), AppTimeZone.ZONE));

    @Test
    void aStuckJobIsCriticalAFailedOneIsAWarning() {
        assertThat(AdminHealthService.queue(SystemQueue.NOTIFICATION_OUTBOX,
                new QueueCounts(3, 1, 4, 1, NOW.minusMinutes(95)), NOW).status()).isEqualTo(HealthStatus.CRITICAL);
        assertThat(AdminHealthService.queue(SystemQueue.NOTIFICATION_OUTBOX,
                new QueueCounts(0, 0, 4, 0, null), NOW).status()).isEqualTo(HealthStatus.WARNING);
        Queue ok = AdminHealthService.queue(SystemQueue.NOTIFICATION_OUTBOX, new QueueCounts(2, 0, 0, 0,
                NOW.minusMinutes(5)), NOW);
        assertThat(ok.status()).isEqualTo(HealthStatus.OK);
        assertThat(ok.oldestWaitingMinutes()).isEqualTo(5);
    }

    @Test
    void pushSuccessLeavesOutPendingDeliveriesAndCountsTheRestAsFailed() {
        Push push = AdminHealthService.push(7, new PushCounts(100, 80, 5, 10));

        assertThat(push.failed()).isEqualTo(5);
        assertThat(push.successRate()).isEqualTo(89);
        assertThat(AdminHealthService.push(7, new PushCounts(3, 0, 0, 3)).successRate()).isNull();
    }

    @Test
    void theOverallStatusIsTheWorstQueueAndStuckMeansOlderThanTheThreshold() {
        when(store.queue(any(), any())).thenReturn(new QueueCounts(0, 0, 0, 0, null));
        when(store.queue(eq(SystemQueue.ACCOUNT_DELETION), any())).thenReturn(new QueueCounts(0, 0, 2, 0, null));
        when(store.push(any())).thenReturn(new PushCounts(0, 0, 0, 0));

        AdminSystemHealthResponse health = service.health();

        assertThat(health.status()).isEqualTo(HealthStatus.WARNING);
        assertThat(health.queues()).extracting(Queue::queue).containsExactly(SystemQueue.values());
        verify(store).queue(SystemQueue.LEARNING_EVENTS, NOW.minusMinutes(30));
        verify(store).push(NOW.minusDays(7));
    }
}
