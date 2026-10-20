package com.example.english_app.repository.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.practice.GrammarPoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GrammarPointRepository extends JpaRepository<GrammarPoint, Short> {

    List<GrammarPoint> findAllByIsActiveTrueOrderByCefrLevelAscSortOrderAscIdAsc();

    List<GrammarPoint> findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(CefrLevel cefrLevel);

    Optional<GrammarPoint> findByIdAndIsActiveTrue(Short id);
}
