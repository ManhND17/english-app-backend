package com.example.english_app.dto.response;

import com.example.english_app.entity.enums.GameType;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** A question as shown to the app; it never carries the expected answer. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QuestionResponse {
    private Long questionId;
    private Short position;
    private GameType gameType;
    private JsonNode prompt;
    /** Null for typed answers (Word Scramble, Fill Context). */
    private List<OptionResponse> options;
}
