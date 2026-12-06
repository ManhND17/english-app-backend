package com.example.english_app.dto.response.roadmap;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** The part of a module scheduled on one day of its stage; the progress fields are only set on API responses. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoadmapModuleDay {

    private int dayNumber;

    private List<Long> contentItemIds;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer doneCount;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("isCompleted")
    private Boolean completed;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<Long> remainingContentItemIds;
}
