package com.example.english_app.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TopicProgressResponse {
    private Short topicId;
    /** Published words of the topic with at least one completed round. */
    private Long completedWords;
    private Long totalWords;
    private Long masteredWords;
}
