package com.example.english_app.repository.ipa;

import com.example.english_app.entity.ipa.PronunciationPracticeLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface PronunciationPracticeLogRepository extends JpaRepository<PronunciationPracticeLog, Long> {

    long countByStudentIdAndPracticedAtGreaterThanEqual(Long studentId, LocalDateTime since);

    @Query("SELECT COUNT(l.id) AS practiceCount, AVG(l.overallScore) AS averageScore, MAX(l.practicedAt) AS lastPracticedAt " +
           "FROM PronunciationPracticeLog l WHERE l.student.id = :studentId AND l.practiceType = 'IPA_PHONEME'")
    PracticeTotals findTotalsByStudentId(@Param("studentId") Long studentId);

    interface PracticeTotals {
        Long getPracticeCount();

        Double getAverageScore();

        LocalDateTime getLastPracticedAt();
    }

    interface WordMaxScoreProjection {
        Long getRefId();

        Short getMaxScore();
    }

    @Query("""
            SELECT l.refId AS refId, MAX(l.overallScore) AS maxScore
            FROM PronunciationPracticeLog l
            WHERE l.student.id = :studentId
              AND l.practiceType = com.example.english_app.entity.enums.PracticeType.IPA_PHONEME
              AND l.practicedAt >= :dayStart
              AND l.practicedAt < :dayEnd
            GROUP BY l.refId
            """)
    List<WordMaxScoreProjection> findDailyWordMaxScores(
            @Param("studentId") Long studentId,
            @Param("dayStart") LocalDateTime dayStart,
            @Param("dayEnd") LocalDateTime dayEnd);

    @Query(value = "SELECT l, w, p FROM PronunciationPracticeLog l " +
                   "JOIN IpaExampleWord w ON l.refId = w.id JOIN w.phoneme p " +
                   "WHERE l.student.id = :studentId AND l.practiceType = 'IPA_PHONEME' " +
                   "AND (:phonemeId IS NULL OR p.id = :phonemeId) " +
                   "ORDER BY l.practicedAt DESC, l.id DESC",
           countQuery = "SELECT COUNT(l) FROM PronunciationPracticeLog l " +
                        "JOIN IpaExampleWord w ON l.refId = w.id " +
                        "WHERE l.student.id = :studentId AND l.practiceType = 'IPA_PHONEME' " +
                        "AND (:phonemeId IS NULL OR w.phoneme.id = :phonemeId)")
    Page<Object[]> findPracticesForTeacher(@Param("studentId") Long studentId, @Param("phonemeId") Short phonemeId,
                                           Pageable pageable);

    @Query("SELECT w.phoneme.id AS phonemeId, AVG(l.overallScore) AS avgScore, MAX(l.overallScore) AS maxScore, COUNT(l.id) AS practiceCount " +
           "FROM PronunciationPracticeLog l " +
           "JOIN IpaExampleWord w ON l.refId = w.id " +
           "WHERE l.student.id = :studentId AND l.practiceType = 'IPA_PHONEME' " +
           "GROUP BY w.phoneme.id")
    List<PhonemeStatProjection> findPhonemeStatsByStudentId(@Param("studentId") Long studentId);

    @Query("SELECT l, w.word, w.ipaTranscription " +
           "FROM PronunciationPracticeLog l " +
           "JOIN IpaExampleWord w ON l.refId = w.id " +
           "WHERE l.student.id = :studentId AND w.phoneme.id = :phonemeId AND l.practiceType = 'IPA_PHONEME' " +
           "ORDER BY l.practicedAt DESC")
    List<Object[]> findHistoryByStudentAndPhonemeRaw(@Param("studentId") Long studentId, @Param("phonemeId") Short phonemeId, Pageable pageable);

    @Query(value = """
            SELECT l, w FROM PronunciationPracticeLog l
            JOIN IpaExampleWord w ON l.refId = w.id
            WHERE l.student.id = :studentId
              AND w.phoneme.id = :phonemeId
              AND l.practiceType = com.example.english_app.entity.enums.PracticeType.IPA_PHONEME
              AND (:exampleWordId IS NULL OR w.id = :exampleWordId)
            ORDER BY l.practicedAt DESC, l.id DESC
            """,
           countQuery = """
            SELECT COUNT(l) FROM PronunciationPracticeLog l
            JOIN IpaExampleWord w ON l.refId = w.id
            WHERE l.student.id = :studentId
              AND w.phoneme.id = :phonemeId
              AND l.practiceType = com.example.english_app.entity.enums.PracticeType.IPA_PHONEME
              AND (:exampleWordId IS NULL OR w.id = :exampleWordId)
            """)
    Page<Object[]> findHistoryPageByStudentAndPhoneme(
            @Param("studentId") Long studentId,
            @Param("phonemeId") Short phonemeId,
            @Param("exampleWordId") Long exampleWordId,
            Pageable pageable);

    @Query("""
            SELECT l, w, p FROM PronunciationPracticeLog l
            JOIN IpaExampleWord w ON l.refId = w.id
            JOIN w.phoneme p
            WHERE l.id = :practiceId
              AND l.student.id = :studentId
              AND l.practiceType = com.example.english_app.entity.enums.PracticeType.IPA_PHONEME
            """)
    List<Object[]> findDetailByIdAndStudentId(
            @Param("practiceId") Long practiceId,
            @Param("studentId") Long studentId);

    @Query("SELECT COUNT(DISTINCT w.phoneme.id) " +
           "FROM PronunciationPracticeLog l " +
           "JOIN IpaExampleWord w ON l.refId = w.id " +
           "WHERE l.student.id = :studentId AND l.practiceType = 'IPA_PHONEME' " +
           "AND w.phoneme.id IN :phonemeIds")
    long countPracticedPhonemeIds(
            @Param("studentId") Long studentId,
            @Param("phonemeIds") List<Short> phonemeIds);

    @Query("SELECT DISTINCT w.phoneme.id " +
           "FROM PronunciationPracticeLog l " +
           "JOIN IpaExampleWord w ON l.refId = w.id " +
           "WHERE l.student.id = :studentId AND l.practiceType = 'IPA_PHONEME' " +
           "AND w.phoneme.id IN :phonemeIds AND l.overallScore >= :minScore")
    List<Short> findPassedPhonemeIds(
            @Param("studentId") Long studentId,
            @Param("phonemeIds") List<Short> phonemeIds,
            @Param("minScore") short minScore);

    @Query("SELECT DISTINCT w.phoneme.id " +
           "FROM PronunciationPracticeLog l " +
           "JOIN IpaExampleWord w ON l.refId = w.id " +
           "WHERE l.student.id = :studentId AND l.practiceType = 'IPA_PHONEME' " +
           "AND w.phoneme.id IN :phonemeIds AND l.overallScore >= :minScore AND l.practicedAt >= :since")
    List<Short> findPassedPhonemeIdsSince(
            @Param("studentId") Long studentId,
            @Param("phonemeIds") List<Short> phonemeIds,
            @Param("minScore") short minScore,
            @Param("since") LocalDateTime since);

    @Query("SELECT COUNT(l.id) FROM PronunciationPracticeLog l " +
           "JOIN IpaExampleWord w ON l.refId = w.id " +
           "WHERE l.student.id = :studentId AND l.practiceType = 'IPA_PHONEME' " +
           "AND w.phoneme.id = :phonemeId AND l.practicedAt >= :since")
    long countPhonemePracticesSince(
            @Param("studentId") Long studentId,
            @Param("phonemeId") Short phonemeId,
            @Param("since") LocalDateTime since);

    /** Pronunciation practice in a time window: attempts and average overall score (end-of-roadmap report). */
    @Query("""
            SELECT COUNT(l.id) AS practiceCount, AVG(l.overallScore) AS averageScore, MAX(l.practicedAt) AS lastPracticedAt
            FROM PronunciationPracticeLog l
            WHERE l.student.id = :studentId AND l.overallScore IS NOT NULL
              AND l.practicedAt >= :from AND l.practicedAt < :to
            """)
    PracticeTotals findTotalsBetween(
            @Param("studentId") Long studentId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to);

    /** Phonemes with their average score in a time window, lowest first. */
    @Query("""
            SELECT p.symbol AS symbol, AVG(l.overallScore) AS averageScore, COUNT(l.id) AS practiceCount
            FROM PronunciationPracticeLog l JOIN IpaExampleWord w ON l.refId = w.id JOIN w.phoneme p
            WHERE l.student.id = :studentId
              AND l.practiceType = com.example.english_app.entity.enums.PracticeType.IPA_PHONEME
              AND l.overallScore IS NOT NULL
              AND l.practicedAt >= :from AND l.practicedAt < :to
            GROUP BY p.id, p.symbol
            ORDER BY AVG(l.overallScore) ASC
            """)
    List<PhonemeScore> findPhonemeScoresBetween(
            @Param("studentId") Long studentId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Pageable pageable);

    interface PhonemeScore {
        String getSymbol();

        Double getAverageScore();

        Long getPracticeCount();
    }

    /** Phonemes of several students with their average score in a time window, lowest first. */
    @Query("""
            SELECT p.symbol AS symbol, AVG(l.overallScore) AS averageScore, COUNT(l.id) AS practiceCount
            FROM PronunciationPracticeLog l JOIN IpaExampleWord w ON l.refId = w.id JOIN w.phoneme p
            WHERE l.student.id IN :studentIds
              AND l.practiceType = com.example.english_app.entity.enums.PracticeType.IPA_PHONEME
              AND l.overallScore IS NOT NULL
              AND l.practicedAt >= :from AND l.practicedAt < :to
            GROUP BY p.id, p.symbol
            HAVING COUNT(l.id) >= :minPractice
            ORDER BY AVG(l.overallScore) ASC
            """)
    List<PhonemeScore> findCoursePhonemeScores(
            @Param("studentIds") java.util.Collection<Long> studentIds,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            @Param("minPractice") long minPractice,
            Pageable pageable);
}
