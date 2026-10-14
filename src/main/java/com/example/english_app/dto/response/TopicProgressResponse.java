package com.example.english_app.dto.response;

import com.example.english_app.entity.vocabulary.Topic;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A topic and the student's progress in it: words done out of the total, to replay and mastered. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TopicProgressResponse {
    private Short topicId;
    private String nameEn;
    private String nameVi;
    private Long done;
    private Long total;
    /** Assignment word lists only. */
    private Long replayNeeded;
    private Long mastered;

    public static TopicProgressResponseBuilder of(Topic topic) {
        return TopicProgressResponse.builder()
                .topicId(topic.getId())
                .nameEn(topic.getNameEn())
                .nameVi(topic.getNameVi());
    }
}
