package com.example.english_app.repository.gamification;

import com.example.english_app.entity.vocabulary.MinigameRoundQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MinigameRoundQuestionRepository extends JpaRepository<MinigameRoundQuestion, Long> {
    List<MinigameRoundQuestion> findByRoundIdOrderByPosition(Long roundId);

    /** The question already answered with this attempt id, so a retried answer returns the stored result. */
    Optional<MinigameRoundQuestion> findByRoundIdAndAttemptId(Long roundId, String attemptId);
}
