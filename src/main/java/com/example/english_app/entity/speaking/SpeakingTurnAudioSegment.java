package com.example.english_app.entity.speaking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One sentence of the partner's voice (MP3), in reading order; written and read through native queries. */
@Entity
@Table(name = "speaking_turn_audio_segments")
@Getter
@NoArgsConstructor
public class SpeakingTurnAudioSegment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "turn_id", nullable = false)
    private Long turnId;
    @Column(name = "segment_index", nullable = false)
    private int segmentIndex;
    @Column(name = "audio_data", columnDefinition = "bytea", nullable = false)
    private byte[] audioData;
}
