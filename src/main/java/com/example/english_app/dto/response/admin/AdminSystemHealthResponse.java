package com.example.english_app.dto.response.admin;

import com.example.english_app.entity.enums.HealthStatus;
import com.example.english_app.entity.enums.SystemQueue;

import java.time.LocalDateTime;
import java.util.List;

/**
 * State of the background work right now.
 *
 * @param stuckMinutes a row waiting or running longer than this counts as stuck
 * @param queues       every queue, in the enum's order
 */
public record AdminSystemHealthResponse(LocalDateTime generatedAt, HealthStatus status, int stuckMinutes,
                                        List<Queue> queues, Push push) {

    /**
     * @param failed               failed for good and still kept (dead letters)
     * @param oldestWaitingMinutes age of the oldest waiting row; null when none waits
     * @param status               CRITICAL when anything is stuck, WARNING when something failed, else OK
     */
    public record Queue(SystemQueue queue, long waiting, long running, long failed, long stuck,
                        Long oldestWaitingMinutes, HealthStatus status) {
    }

    /**
     * Push deliveries of the notifications created in the last {@code windowDays} days, one per device.
     *
     * @param invalidTokens the device dropped the app or the token expired: not a sending failure
     * @param failed        neither sent, invalid nor pending
     * @param successRate   sent / (deliveries - pending) in percent; null when nothing was attempted
     */
    public record Push(int windowDays, long deliveries, long sent, long invalidTokens, long pending, long failed,
                       Integer successRate) {
    }
}
