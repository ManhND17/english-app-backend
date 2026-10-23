package com.example.english_app.repository.speaking;

import com.example.english_app.entity.speaking.SpeakingTurn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SpeakingTurnRepository extends JpaRepository<SpeakingTurn, Long> {

    List<SpeakingTurn> findBySessionIdOrderByTurnIndexAscIdAsc(Long sessionId);

    /** Same turns and order, without loading the recorded audio. */
    @Query("""
            SELECT new com.example.english_app.repository.speaking.SpeakingTurnSummary(
                t.id, t.turnIndex, t.speaker, t.status, t.evaluationStatus, t.errorCode, t.audioStatus,
                t.audioErrorCode, t.audioAnalysisStatus, t.durationSeconds, t.transcriptText, t.audioUrl,
                t.audioMetricsJson, t.grammarErrorsJson, t.vocabularySuggestionsJson, t.responseTextReady,
                t.createdAt, CASE WHEN t.audioData IS NOT NULL THEN true ELSE false END)
            FROM SpeakingTurn t
            WHERE t.session.id = :sessionId
            ORDER BY t.turnIndex ASC, t.id ASC
            """)
    List<SpeakingTurnSummary> findSummariesBySessionId(@Param("sessionId") Long sessionId);

    Optional<SpeakingTurn> findBySessionIdAndRequestKey(Long sessionId, String requestKey);
}
