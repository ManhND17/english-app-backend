package com.example.english_app.dto.response.roadmap;

import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class RoadmapVersionDetailResponse {
    RoadmapVersionSummaryResponse summary;
    /** The roadmap exactly as generated for this version. */
    RoadmapResponse roadmap;
    /** Stored progress of this version; read-only, never recalculated for superseded roadmaps. */
    List<RoadmapVersionModuleResponse> modules;
}
