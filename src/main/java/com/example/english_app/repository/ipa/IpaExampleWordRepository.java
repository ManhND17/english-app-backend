package com.example.english_app.repository.ipa;

import com.example.english_app.entity.ipa.IpaExampleWord;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
