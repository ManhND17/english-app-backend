package com.example.english_app.dto.response.roadmap;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoadmapStageDay {

    private int dayNumber;

    private int totalCount;

    private int doneCount;

    @JsonProperty("isCompleted")
    private boolean completed;
}
