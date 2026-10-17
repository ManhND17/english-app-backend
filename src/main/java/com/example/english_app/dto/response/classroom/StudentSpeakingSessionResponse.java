package com.example.english_app.dto.response.classroom;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/** One speaking session in the teacher's list; the full report comes from the session detail endpoint. */
@Data
@Builder
public class StudentSpeakingSessionResponse {
    private Long sessionId;
    private Integer scenarioId;
    private String scenarioTitle;
    private String cefrLevel;
    /** ONGOING, EVALUATING, COMPLETED, … as stored on the session. */
    private String status;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private Integer durationSeconds;
    private Short taskCompletionScore;
    private Short fluencyScore;
    private Short intonationScore;
    private Short hintUsedCount;
    /** The AI's short overall comment, when the report has one. */
    private String overallFeedback;
}
