package com.example.english_app.repository.ipa;

import com.example.english_app.entity.ipa.IpaExampleWord;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IpaExampleWordRepository extends JpaRepository<IpaExampleWord, Long> {

    /** Course-library example words of a phoneme: hidden from learners in the phoneme detail. */
    @Query("SELECT w.id FROM IpaExampleWord w WHERE w.phoneme.id = :phonemeId "
            + "AND w.contentScope = com.example.english_app.entity.enums.ContentScope.COURSE")
    Set<Long> findCourseWordIds(@Param("phonemeId") Short phonemeId);


    @Override
    @EntityGraph(attributePaths = "phoneme")
    Optional<IpaExampleWord> findById(Long id);

    /** Shared-library words outside {@code usedIds} (never empty), those of a phoneme no used word covers first. */
    @Query("SELECT w FROM IpaExampleWord w "
            + "WHERE w.contentScope = com.example.english_app.entity.enums.ContentScope.SYSTEM "
            + "AND w.id NOT IN :usedIds "
            + "ORDER BY CASE WHEN EXISTS (SELECT 1 FROM IpaExampleWord u WHERE u.phoneme = w.phoneme "
            + "AND u.id IN :usedIds) THEN 1 ELSE 0 END, w.phoneme.id, w.id")
    List<IpaExampleWord> findUnusedSystemWords(@Param("usedIds") Collection<Long> usedIds, Pageable pageable);
}
