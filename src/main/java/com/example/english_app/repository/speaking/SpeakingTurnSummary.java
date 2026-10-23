package com.example.english_app.repository.speaking;

import com.example.english_app.entity.enums.SpeakerRole;
import com.example.english_app.entity.speaking.SpeakingTurn;

import java.time.LocalDateTime;

/**
 * A speaking turn without its recorded audio ({@code audio_data}, up to 5 MB): what the polled streaming snapshot
 * needs. {@code hasStoredAudio} says whether the audio is kept in the database (served by the turn audio endpoint).
 */
public record SpeakingTurnSummary(
        Long id,
        Integer turnIndex,
        SpeakerRole speaker,
        String status,
        String evaluationStatus,
        String errorCode,
        String audioStatus,
        String audioErrorCode,
        String audioAnalysisStatus,
        Double durationSeconds,
        String transcriptText,
        String audioUrl,
        String audioMetricsJson,
        String grammarErrorsJson,
        String vocabularySuggestionsJson,
        boolean responseTextReady,
        LocalDateTime createdAt,
        boolean hasStoredAudio) {

    /** A detached, read-only turn (no session, no audio) so the usual mapping applies; never saved. */
    public SpeakingTurn toTurn() {
        return SpeakingTurn.builder()
                .id(id)
                .turnIndex(turnIndex)
                .speaker(speaker)
                .status(status)
                .evaluationStatus(evaluationStatus)
                .errorCode(errorCode)
                .audioStatus(audioStatus)
                .audioErrorCode(audioErrorCode)
                .audioAnalysisStatus(audioAnalysisStatus)
                .durationSeconds(durationSeconds)
                .transcriptText(transcriptText)
                .audioUrl(audioUrl)
                .audioMetricsJson(audioMetricsJson)
                .grammarErrorsJson(grammarErrorsJson)
                .vocabularySuggestionsJson(vocabularySuggestionsJson)
                .responseTextReady(responseTextReady)
                .createdAt(createdAt)
                .build();
    }
}
