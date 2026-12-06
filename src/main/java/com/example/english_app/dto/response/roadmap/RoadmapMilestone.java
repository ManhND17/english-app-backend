package com.example.english_app.dto.response.roadmap;

import com.example.english_app.entity.enums.RoadmapItemStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Một chặng của lộ trình. {@code weekNumber} là số thứ tự chặng (tên giữ lại để không phá API mobile),
 * không phải tuần lịch; {@code title} chỉ là tên chủ đề, client tự ghép "Chặng N".
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoadmapMilestone {

    private int weekNumber;

    private String title;

    private String description;

    private List<RoadmapModule> modules;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private RoadmapItemStatus status;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("isCompleted")
    private Boolean completed;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("isAccessible")
    private Boolean accessible;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Double progressPercent;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private RoadmapUnlockCondition unlockCondition;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer currentDay;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<RoadmapStageDay> days;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private RoadmapCheckpointInfo checkpoint;
}
