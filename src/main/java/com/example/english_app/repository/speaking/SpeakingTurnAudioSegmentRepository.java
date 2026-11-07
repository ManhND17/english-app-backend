package com.example.english_app.repository.speaking;

import com.example.english_app.entity.speaking.SpeakingTurnAudioSegment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SpeakingTurnAudioSegmentRepository extends JpaRepository<SpeakingTurnAudioSegment, Long> {

    /** A sentence read again by a retried attempt replaces the earlier one. */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into speaking_turn_audio_segments(turn_id, segment_index, audio_data)
            values (:turnId, :segmentIndex, :audio)
            on conflict (turn_id, segment_index) do update set audio_data=excluded.audio_data,
                created_at=CURRENT_TIMESTAMP
            """, nativeQuery = true)
    void upsert(@Param("turnId") Long turnId, @Param("segmentIndex") int segmentIndex, @Param("audio") byte[] audio);

    @Modifying(flushAutomatically = true)
    @Query(value = "delete from speaking_turn_audio_segments where turn_id=:turnId", nativeQuery = true)
    void deleteByTurnId(@Param("turnId") Long turnId);

    /** Which sentences of which turns are ready, without their audio: what the streaming snapshot polls. */
    interface SegmentRef {
        Long getTurnId();
        int getSegmentIndex();
    }

    @Query(value = """
            select s.turn_id as turnId, s.segment_index as segmentIndex
            from speaking_turn_audio_segments s join speaking_turns t on t.id=s.turn_id
            where t.session_id=:sessionId order by s.turn_id, s.segment_index
            """, nativeQuery = true)
    List<SegmentRef> findRefsBySessionId(@Param("sessionId") Long sessionId);

    @Query(value = "select audio_data from speaking_turn_audio_segments where turn_id=:turnId and segment_index=:segmentIndex",
            nativeQuery = true)
    Optional<byte[]> findAudio(@Param("turnId") Long turnId, @Param("segmentIndex") int segmentIndex);

    @Query(value = "select audio_data from speaking_turn_audio_segments where turn_id=:turnId order by segment_index",
            nativeQuery = true)
    List<byte[]> findAudioInOrder(@Param("turnId") Long turnId);
}
