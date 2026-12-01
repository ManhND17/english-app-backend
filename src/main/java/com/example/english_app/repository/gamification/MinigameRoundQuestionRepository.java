package com.example.english_app.repository.gamification;

import com.example.english_app.dto.response.WrongWordResponse;
import com.example.english_app.entity.vocabulary.MinigameRoundQuestion;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface MinigameRoundQuestionRepository extends JpaRepository<MinigameRoundQuestion, Long> {
    List<MinigameRoundQuestion> findByRoundIdOrderByPosition(Long roundId);

    /** Questions of these rounds, e.g. to find the game types a word was answered wrong in. */
    List<MinigameRoundQuestion> findByRoundIdIn(Collection<Long> roundIds);

    /** Words the student answered wrong most often, across every topic. */
    @Query("select new com.example.english_app.dto.response.WrongWordResponse(" +
           "q.round.vocabulary.id, q.round.vocabulary.word, count(q)) from MinigameRoundQuestion q " +
           "where q.round.student.id = :studentId and q.correct = false and q.round.vocabulary is not null " +
           "group by q.round.vocabulary.id, q.round.vocabulary.word order by count(q) desc, q.round.vocabulary.id")
    List<WrongWordResponse> findMostWrongWordsOfStudent(@Param("studentId") Long studentId, Pageable pageable);

    /** Words of the topic the student answered wrong most often. */
    @Query("select new com.example.english_app.dto.response.WrongWordResponse(" +
           "q.round.vocabulary.id, q.round.vocabulary.word, count(q)) from MinigameRoundQuestion q " +
           "where q.round.student.id = :studentId and q.round.vocabulary.topic.id = :topicId and q.correct = false " +
           "group by q.round.vocabulary.id, q.round.vocabulary.word order by count(q) desc, q.round.vocabulary.id")
    List<WrongWordResponse> findMostWrongWords(@Param("studentId") Long studentId, @Param("topicId") Short topicId,
            Pageable pageable);
}
