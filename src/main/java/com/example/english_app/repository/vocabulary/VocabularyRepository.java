package com.example.english_app.repository.vocabulary;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.Vocabulary;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;

public interface VocabularyRepository extends JpaRepository<Vocabulary, Long> {
    boolean existsByWord(String word);
    
    long countByTopicId(Short topicId);

    @Query("SELECT v.id FROM Vocabulary v " +
           "WHERE v.topic.id = :topicId " +
           "AND v.status = com.example.english_app.entity.enums.VocabularyStatus.PUBLISHED " +
           "ORDER BY v.id")
    List<Long> findPublishedIdsByTopicId(@Param("topicId") Short topicId);

    @Query("SELECT v.topic.id, COUNT(v) FROM Vocabulary v " +
           "WHERE v.topic.id IN :topicIds " +
           "AND (:publishedOnly = false OR v.status = com.example.english_app.entity.enums.VocabularyStatus.PUBLISHED) " +
           "GROUP BY v.topic.id")
    List<Object[]> countVocabulariesByTopicIds(
            @Param("topicIds") List<Short> topicIds,
            @Param("publishedOnly") boolean publishedOnly);

    @Query("SELECT COUNT(v) FROM Vocabulary v " +
           "WHERE v.topic.id = :topicId " +
           "AND (:publishedOnly = false OR v.status = com.example.english_app.entity.enums.VocabularyStatus.PUBLISHED)")
    long countVocabulariesByTopicId(
            @Param("topicId") Short topicId,
            @Param("publishedOnly") boolean publishedOnly);

    @EntityGraph(attributePaths = {"topic", "createdBy"})
    @Query("SELECT v FROM Vocabulary v WHERE " +
        "(:topicId IS NULL OR v.topic.id = :topicId) AND " +
        "(:createdById IS NULL OR v.createdBy.id = :createdById) AND " + 
        "(:status IS NULL OR v.status = :status) AND " +
        "(:cefrLevel IS NULL OR v.cefrLevel = :cefrLevel) AND " +
        "(:activeTopicOnly = false OR v.topic.isActive = true) AND " +
        "(:wordSearch IS NULL OR LOWER(v.word) LIKE LOWER(CONCAT('%', CAST(:wordSearch AS string), '%')))")
    Page<Vocabulary> filterVocabularies(
            @Param("topicId") Short topicId,
            @Param("createdById") Long createdById,
            @Param("status") VocabularyStatus status,
            @Param("cefrLevel") CefrLevel cefrLevel,
            @Param("activeTopicOnly") boolean activeTopicOnly,
            @Param("wordSearch") String wordSearch,
            Pageable pageable);

    @Query(value = """
        SELECT v.* FROM vocabularies v
        WHERE v.topic_id IN (:topicIds)
        AND v.status = 'PUBLISHED'
        AND EXISTS (SELECT 1 FROM topics t WHERE t.id = v.topic_id AND t.is_active = true)
        AND NOT EXISTS (
            SELECT 1 FROM student_vocabulary_progress svp 
            WHERE svp.vocabulary_id = v.id AND svp.student_id = :studentId
        )
        ORDER BY RANDOM()
        LIMIT :limit
        """, nativeQuery = true)
    List<Vocabulary> findRandomNewVocabularies(
        @Param("topicIds") List<Long> topicIds, 
        @Param("studentId") Long studentId, 
        @Param("limit") int limit);

    @Query("SELECT v FROM Vocabulary v JOIN FETCH v.topic t " +
           "WHERE t.id IN :topicIds " +
           "AND v.status = com.example.english_app.entity.enums.VocabularyStatus.PUBLISHED " +
           "AND t.isActive = true " +
           "AND NOT EXISTS (SELECT 1 FROM StudentVocabularyProgress p " +
           "WHERE p.vocabulary = v AND p.student.id = :studentId) " +
           "ORDER BY v.id")
    List<Vocabulary> findDeterministicNewVocabularies(
            @Param("topicIds") List<Long> topicIds,
            @Param("studentId") Long studentId,
            Pageable pageable);

    /**
     * Published words of the topic other than {@code excludeId} that have a meaning, for wrong answer choices, in random
     * order: with the page limit, ordering by id would always offer the same oldest words of a large topic.
     */
    @Query("SELECT v FROM Vocabulary v WHERE v.topic.id = :topicId AND v.id <> :excludeId " +
           "AND v.status = com.example.english_app.entity.enums.VocabularyStatus.PUBLISHED " +
           "AND v.definitionVi IS NOT NULL ORDER BY FUNCTION('random')")
    List<Vocabulary> findDistractorsInTopic(@Param("topicId") Short topicId, @Param("excludeId") Long excludeId,
            Pageable pageable);

    /** Same (random order), from other topics of the same CEFR level, when the topic itself has too few words. */
    @Query("SELECT v FROM Vocabulary v WHERE v.cefrLevel = :cefrLevel AND v.topic.id <> :topicId " +
           "AND v.status = com.example.english_app.entity.enums.VocabularyStatus.PUBLISHED " +
           "AND v.definitionVi IS NOT NULL ORDER BY FUNCTION('random')")
    List<Vocabulary> findDistractorsByCefr(@Param("cefrLevel") CefrLevel cefrLevel, @Param("topicId") Short topicId,
            Pageable pageable);

    List<Vocabulary> findByTopicIdAndStatusOrderById(Short topicId, VocabularyStatus status);

    List<Vocabulary> findByIdInAndStatusOrderById(Collection<Long> ids, VocabularyStatus status);

    /** Words written by a deleted account stay in the library, without an author. */
    @org.springframework.data.jpa.repository.Modifying
    @Query("update Vocabulary v set v.createdBy = null where v.createdBy.id = :userId")
    int clearCreatedBy(@Param("userId") Long userId);
}
