package com.example.english_app.dto.response.roadmap;

import com.example.english_app.entity.enums.RoadmapCheckpointState;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** The end-of-stage quiz of a stage that needs one; API only, never stored in the roadmap. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoadmapCheckpointInfo {
    private RoadmapCheckpointState state;
    private int questionCount;
    private int passPercent;
    private int attempts;
    private Integer bestScorePercent;
}
