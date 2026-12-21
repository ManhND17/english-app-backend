package com.example.english_app.dto.response.demo;

import java.time.LocalDateTime;

/** lastResult and lastError describe the most recent finished run; both null before the first one. */
public record DemoCourseFillStatusResponse(
        boolean running,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        DemoCourseFillResponse lastResult,
        String lastError) {
}
