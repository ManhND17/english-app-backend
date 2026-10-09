package com.example.english_app.dto.response.roadmap;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class RoadmapVersionModuleResponse {
    int weekNumber;
    String moduleKey;
    String moduleType;
    int doneCount;
    int totalCount;
    String status;
}
