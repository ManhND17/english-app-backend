package com.example.english_app.repository.vocabulary;

import com.example.english_app.entity.vocabulary.VocabularyReviewWord;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VocabularyReviewWordRepository extends JpaRepository<VocabularyReviewWord, Long> {

    @EntityGraph(attributePaths = "vocabulary")
    List<VocabularyReviewWord> findBySessionIdOrderById(Long sessionId);
}
