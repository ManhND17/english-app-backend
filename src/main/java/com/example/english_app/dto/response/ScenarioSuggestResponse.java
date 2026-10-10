package com.example.english_app.dto.response;

import java.util.List;

import com.example.english_app.dto.request.CustomScenarioRequest;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScenarioSuggestResponse {
    private boolean rejected;
    /** Vietnamese reason when {@code rejected}. */
    private String rejectReason;
    /** Same shape as the create body; {@code null} when rejected. Nothing is saved. */
    private CustomScenarioRequest suggestion;
    private List<Change> changes;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Change {
        /** title, situation, aiRole, aiBehavior, goals or hints. */
        private String field;
        /** Vietnamese, one sentence. */
        private String note;
    }
}
