package com.example.english_app.repository.vocabulary;

import com.example.english_app.entity.enums.VocabularyReviewMode;
import com.example.english_app.entity.enums.VocabularyReviewStatus;
import com.example.english_app.entity.vocabulary.VocabularyReviewSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface VocabularyReviewSessionRepository extends JpaRepository<VocabularyReviewSession, Long> {

    Optional<VocabularyReviewSession> findByIdAndStudentId(Long id, Long studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from VocabularyReviewSession s where s.id = :id and s.studentId = :studentId")
    Optional<VocabularyReviewSession> findByIdAndStudentIdForUpdate(@Param("id") Long id,
                                                                    @Param("studentId") Long studentId);

    Optional<VocabularyReviewSession> findFirstByStudentIdAndModeAndStatusOrderByStartedAtDesc(
            Long studentId, VocabularyReviewMode mode, VocabularyReviewStatus status);
}
