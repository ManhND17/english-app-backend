package com.example.english_app.entity.speaking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A row marks that the session's XP was granted; its key is what makes the grant happen only once. */
@Entity
@Table(name = "speaking_reward_ledger")
@Getter
@NoArgsConstructor
public class SpeakingRewardLedger {
    @Id
    @Column(name = "session_id")
    private Long sessionId;
}
