package com.example.english_app.repository.vocabulary;

import com.example.english_app.entity.vocabulary.VocabularyReviewAnswer;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VocabularyReviewAnswerRepository extends JpaRepository<VocabularyReviewAnswer, Long> {

    interface TimingSummary {
        long getAnswers();

        Double getMedianMs();
    }

    @EntityGraph(attributePaths = {"reviewWord", "reviewWord.vocabulary"})
    List<VocabularyReviewAnswer> findByReviewWordSessionIdOrderByPositionAscIdAsc(Long sessionId);

    /** Median time of the learner's last correct answers of one exercise type. */
    @Query(value = "SELECT COUNT(*) AS \"answers\", "
            + "percentile_cont(0.5) WITHIN GROUP (ORDER BY t.response_ms) AS \"medianMs\" "
            + "FROM (SELECT a.response_ms FROM vocabulary_review_answers a "
            + "JOIN vocabulary_review_words w ON w.id = a.review_word_id "
            + "JOIN vocabulary_review_sessions s ON s.id = w.session_id "
            + "WHERE s.student_id = :studentId AND a.exercise_type = :exerciseType AND a.correct = TRUE "
            + "AND a.response_ms IS NOT NULL ORDER BY a.answered_at DESC LIMIT :window) t",
            nativeQuery = true)
    TimingSummary summarizeTiming(@Param("studentId") Long studentId, @Param("exerciseType") String exerciseType,
                                  @Param("window") int window);

    @Query("select a from VocabularyReviewAnswer a join fetch a.reviewWord w "
            + "where w.vocabulary.id = :vocabularyId and a.answeredAt is not null "
            + "and w.sessionId in (select s.id from VocabularyReviewSession s where s.studentId = :studentId) "
            + "order by a.answeredAt desc, a.id desc")
    List<VocabularyReviewAnswer> findHistory(@Param("studentId") Long studentId,
                                             @Param("vocabularyId") Long vocabularyId, Pageable pageable);
}
