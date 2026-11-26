package com.example.english_app.dto.response.limit;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "data của lỗi gửi quá nhanh hoặc hệ thống bận (4029, 9455, 9502, 9503)")
public record RetryDetails(@Schema(description = "Số giây nên chờ trước khi thử lại", example = "20") int retryAfterSeconds) {

    /** For counters that reset every clock minute. */
    public static RetryDetails untilNextMinute() {
        return new RetryDetails((int) (60 - (System.currentTimeMillis() / 1000) % 60));
    }
}
