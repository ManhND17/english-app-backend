package com.example.english_app.repository.gamification;

import com.example.english_app.entity.vocabulary.MinigameRound;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MinigameRoundRepository extends JpaRepository<MinigameRound, Long> {
    Optional<MinigameRound> findByIdAndStudentId(Long id, Long studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from MinigameRound r where r.id = :id and r.student.id = :studentId")
    Optional<MinigameRound> findByIdAndStudentIdForUpdate(@Param("id") Long id, @Param("studentId") Long studentId);

    /** The student's open round of the word; at most one exists (unique index uk_minigame_rounds_open_word). */
    @Query("select r from MinigameRound r where r.student.id = :studentId and r.vocabulary.id = :vocabularyId " +
           "and r.status = com.example.english_app.entity.enums.MinigameRoundStatus.IN_PROGRESS")
    Optional<MinigameRound> findOpenRound(@Param("studentId") Long studentId, @Param("vocabularyId") Long vocabularyId);

    /** Published words of the topic the student has completed at least one round of. */
    @Query("select count(distinct r.vocabulary.id) from MinigameRound r where r.student.id = :studentId " +
           "and r.topic.id = :topicId and r.status = com.example.english_app.entity.enums.MinigameRoundStatus.COMPLETED " +
           "and r.vocabulary.status = com.example.english_app.entity.enums.VocabularyStatus.PUBLISHED")
    long countCompletedWordsInTopic(@Param("studentId") Long studentId, @Param("topicId") Short topicId);
}
