package com.example.english_app.repository.ipa;

import com.example.english_app.entity.ipa.IpaExampleWord;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface IpaExampleWordRepository extends JpaRepository<IpaExampleWord, Long> {

    @Override
    @EntityGraph(attributePaths = "phoneme")
    Optional<IpaExampleWord> findById(Long id);
}
