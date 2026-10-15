package com.example.english_app.repository.gamification;

import com.example.english_app.entity.vocabulary.MinigameRound;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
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

    String COMPLETED = "com.example.english_app.entity.enums.MinigameRoundStatus.COMPLETED";
    String IN_PROGRESS = "com.example.english_app.entity.enums.MinigameRoundStatus.IN_PROGRESS";

    /** A student's rounds of one word, summed up for its word status. */
    record WordRoundSummary(Long studentId, Long vocabularyId, LocalDateTime completedAfterCutoff,
            LocalDateTime lastCompletedAt, Long openRounds) {
    }

    /** Per student and word of the topic: latest completion after {@code cutoff}, latest completion, open rounds. */
    @Query("select new com.example.english_app.repository.gamification.MinigameRoundRepository$WordRoundSummary(" +
           "r.student.id, r.vocabulary.id, " +
           "max(case when r.status = " + COMPLETED + " and r.completedAt > :cutoff then r.completedAt end), " +
           "max(case when r.status = " + COMPLETED + " then r.completedAt end), " +
           "sum(case when r.status = " + IN_PROGRESS + " then 1L else 0L end)) " +
           "from MinigameRound r where r.student.id in :studentIds and r.topic.id = :topicId " +
           "and r.vocabulary is not null group by r.student.id, r.vocabulary.id")
    List<WordRoundSummary> summarizeWords(@Param("studentIds") Collection<Long> studentIds,
            @Param("topicId") Short topicId, @Param("cutoff") LocalDateTime cutoff);

    /** The student's rounds of these words completed after {@code cutoff}, newest first. */
    @EntityGraph(attributePaths = "vocabulary")
    @Query("select r from MinigameRound r where r.student.id = :studentId and r.vocabulary.id in :vocabularyIds " +
           "and r.status = " + COMPLETED + " and r.completedAt > :cutoff order by r.completedAt desc")
    List<MinigameRound> findCompletedAfter(@Param("studentId") Long studentId,
            @Param("vocabularyIds") Collection<Long> vocabularyIds, @Param("cutoff") LocalDateTime cutoff);

    /** The student's latest completed round of each of these words. */
    @Query("select r from MinigameRound r where r.student.id = :studentId and r.vocabulary.id in :vocabularyIds " +
           "and r.status = " + COMPLETED + " and r.completedAt = (select max(r2.completedAt) from MinigameRound r2 " +
           "where r2.student = r.student and r2.vocabulary = r.vocabulary and r2.status = " + COMPLETED + ")")
    List<MinigameRound> findLatestCompletedRounds(@Param("studentId") Long studentId,
            @Param("vocabularyIds") Collection<Long> vocabularyIds);

    /** The student's word rounds, newest first, optionally of one word and/or one topic. */
    @EntityGraph(attributePaths = {"vocabulary", "topic"})
    @Query("select r from MinigameRound r where r.student.id = :studentId and r.vocabulary is not null " +
           "and (:vocabularyId is null or r.vocabulary.id = :vocabularyId) " +
           "and (:topicId is null or r.topic.id = :topicId) order by r.startedAt desc, r.id desc")
    Page<MinigameRound> findHistory(@Param("studentId") Long studentId, @Param("vocabularyId") Long vocabularyId,
            @Param("topicId") Short topicId, Pageable pageable);

    /** Average score of the student's completed word rounds in the topic; null before the first one. */
    @Query("select avg(r.score) from MinigameRound r where r.student.id = :studentId and r.topic.id = :topicId " +
           "and r.vocabulary is not null and r.status = " + COMPLETED)
    Double averageScoreInTopic(@Param("studentId") Long studentId, @Param("topicId") Short topicId);

    /** XP the student earned in the topic's word rounds, finished or not. */
    @Query("select coalesce(sum(r.xpEarned), 0) from MinigameRound r where r.student.id = :studentId " +
           "and r.topic.id = :topicId and r.vocabulary is not null")
    long totalXpInTopic(@Param("studentId") Long studentId, @Param("topicId") Short topicId);
}
