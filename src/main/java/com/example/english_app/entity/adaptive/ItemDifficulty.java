package com.example.english_app.entity.adaptive;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Elo difficulty of a practice question, learned from every answer to it. */
@Entity
@Table(name = "item_difficulties")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ItemDifficulty {

    @Id
    @Column(name = "item_id")
    private Long itemId;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal rating;

    @Builder.Default
    @Column(name = "answer_count", nullable = false)
    private Integer answerCount = 0;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
