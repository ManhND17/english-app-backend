package com.example.english_app.repository.practice;

import com.example.english_app.entity.practice.GrammarPoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GrammarPointRepository extends JpaRepository<GrammarPoint, Short> {
}
