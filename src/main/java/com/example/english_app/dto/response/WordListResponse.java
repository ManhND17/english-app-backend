package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.LearningStatus;
import com.example.english_app.entity.enums.WordStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/** The words of a topic or of a vocabulary assignment, with the student's status of each. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WordListResponse {
    private TopicProgressResponse topic;
    /** Open vocabulary assignments of this topic, for the reminder on the topic screen. */
    private List<ActiveAssignmentResponse> activeAssignments;
    /** First word still to play; null when every word is completed. */
    private Long nextVocabularyId;
    /** Words to play first come first: in progress, to replay, not started, completed. */
    private List<Item> words;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private Long vocabularyId;
        private String word;
        private String imageUrl;
        private WordStatus status;
        /** Score of the latest completed round; null if the word was never completed. */
        private Short lastScore;
        private LocalDateTime lastCompletedAt;
        /** SM-2 status; null if the student never studied the word. */
        private LearningStatus learningStatus;
    }
}
