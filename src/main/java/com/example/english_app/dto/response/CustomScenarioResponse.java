package com.example.english_app.dto.response;

import java.time.LocalDateTime;
import java.util.List;

import com.example.english_app.entity.enums.CefrLevel;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class CustomScenarioResponse {
    /** Pass as {@code scenarioId} to {@code POST /api/v1/speaking-session/start}. */
    private Integer id;
    private String title;
    private String situation;
    private String aiRole;
    private String aiBehavior;
    private List<String> goals;
    private CefrLevel cefrLevel;
    private List<String> hints;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
