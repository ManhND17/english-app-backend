package com.example.english_app.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** A student's results in one topic (business doc 2.6). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TopicHistoryResponse {
    private TopicProgressResponse topic;
    /** Average score of completed rounds; null before the first one. */
    private Double averageScore;
    private Long totalXp;
    private List<WrongWordResponse> frequentlyWrongWords;
    private List<MinigameRoundResponse> recentRounds;
}
