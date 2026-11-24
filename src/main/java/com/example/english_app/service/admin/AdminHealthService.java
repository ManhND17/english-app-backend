package com.example.english_app.service.admin;

import com.example.english_app.config.AdminDashboardProperties;
import com.example.english_app.dto.response.admin.AdminSystemHealthResponse;
import com.example.english_app.dto.response.admin.AdminSystemHealthResponse.Push;
import com.example.english_app.dto.response.admin.AdminSystemHealthResponse.Queue;
import com.example.english_app.entity.enums.HealthStatus;
import com.example.english_app.entity.enums.SystemQueue;
import com.example.english_app.repository.admin.AdminHealthStore;
import com.example.english_app.repository.admin.AdminHealthStore.PushCounts;
import com.example.english_app.repository.admin.AdminHealthStore.QueueCounts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminHealthService {

    private final AdminHealthStore store;
    private final AdminDashboardProperties properties;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AdminSystemHealthResponse health() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Queue> queues = queues(now);
        int windowDays = Math.max(1, properties.getPushWindowDays());
        Push push = push(windowDays, store.push(now.minusDays(windowDays)));
        HealthStatus overall = queues.stream().map(Queue::status)
                .max(Comparator.naturalOrder()).orElse(HealthStatus.OK);
        return new AdminSystemHealthResponse(now, overall, properties.getStuckJobMinutes(), queues, push);
    }

    /** Stuck jobs across every queue, for the overview's alert. */
    @Transactional(readOnly = true)
    public long stuckJobs() {
        return queues(LocalDateTime.now(clock)).stream().mapToLong(Queue::stuck).sum();
    }

    private List<Queue> queues(LocalDateTime now) {
        LocalDateTime stuckBefore = now.minusMinutes(properties.getStuckJobMinutes());
        List<Queue> queues = new ArrayList<>();
        for (SystemQueue queue : SystemQueue.values()) {
            queues.add(queue(queue, store.queue(queue, stuckBefore), now));
        }
        return queues;
    }

    static Queue queue(SystemQueue queue, QueueCounts counts, LocalDateTime now) {
        Long oldestMinutes = counts.oldestWaiting() == null ? null
                : Math.max(0, Duration.between(counts.oldestWaiting(), now).toMinutes());
        HealthStatus status = counts.stuck() > 0 ? HealthStatus.CRITICAL
                : counts.failed() > 0 ? HealthStatus.WARNING : HealthStatus.OK;
        return new Queue(queue, counts.waiting(), counts.running(), counts.failed(), counts.stuck(), oldestMinutes,
                status);
    }

    static Push push(int windowDays, PushCounts counts) {
        long attempted = counts.deliveries() - counts.pending();
        long failed = Math.max(0, attempted - counts.sent() - counts.invalidTokens());
        Integer rate = attempted > 0 ? (int) Math.round(counts.sent() * 100.0 / attempted) : null;
        return new Push(windowDays, counts.deliveries(), counts.sent(), counts.invalidTokens(), counts.pending(),
                failed, rate);
    }
}
