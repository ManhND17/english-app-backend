package com.example.english_app.dto.response.roadmap;

import com.example.english_app.entity.enums.RoadmapCheckpointStatus;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** An end-of-stage quiz; the right options and the score are only filled once it is submitted. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoadmapCheckpointResponse {
    private Long checkpointId;
    private int roadmapVersion;
    private int weekNumber;
    private RoadmapCheckpointStatus status;
    private int totalCount;
    private int passPercent;
    private Integer correctCount;
    private Integer scorePercent;
    @JsonProperty("isPassed")
    private Boolean passed;
    private LocalDateTime submittedAt;
    private List<Question> questions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Question {
        private int index;
        private Long vocabularyId;
        private String word;
        private String ipa;
        private String audioUrl;
        /** Vietnamese meanings to choose from. */
        private List<String> options;
        private Integer correctOption;
        private Integer chosenOption;
        @JsonProperty("isCorrect")
        private Boolean correct;
    }
}
