package com.example.english_app.dto.response.classroom;

import com.example.english_app.dto.response.SpeakingSessionResponse;
import com.example.english_app.dto.response.practice.SkillExerciseResultResponse;
import com.example.english_app.entity.enums.ModuleType;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Summary of the learning result referenced by a submission. Fields not relevant to
 * {@link #moduleType} are null: PRONUNCIATION uses overall/fluency/completeness/stress/audio/pronunciationDetail,
 * VOCABULARY uses overall (average)/duration/vocabularySnapshot (submissions before V85: one round's score/correctCount/totalQuestions/duration/xp),
 * SPEAKING uses taskCompletion/fluency/intonation/xp/speakingSessionResult,
 * READING/LISTENING/GRAMMAR use overall/correctCount/totalQuestions/duration/skillExerciseResult.
 */
@Data
@Builder
public class SubmissionResultResponse {
    private ModuleType moduleType;
    private Long resultId;
    private LocalDateTime completedAt;
    private Integer overallScore;
    private Integer fluencyScore;
    private Integer completenessScore;
    private Integer taskCompletionScore;
    private Integer intonationScore;
    private Boolean stressCorrect;
    private String studentAudioUrl;
    private Integer correctCount;
    private Integer totalQuestions;
    private Integer durationSeconds;
    private Integer xpEarned;
    /** VOCABULARY: the word list frozen when submitted (word, latest round score, attempts, games answered wrong). */
    private JsonNode vocabularySnapshot;
    /** READING, LISTENING, GRAMMAR: the graded attempt, question by question, with the transcript of a listening. */
    private SkillExerciseResultResponse skillExerciseResult;
    /** SPEAKING: the complete speaking session details (turns with student audio, AI turns, evaluation breakdown). */
    private SpeakingSessionResponse speakingSessionResult;
    /** PRONUNCIATION: detailed Azure phoneme analysis and word metadata. */
    private JsonNode pronunciationDetail;
}
