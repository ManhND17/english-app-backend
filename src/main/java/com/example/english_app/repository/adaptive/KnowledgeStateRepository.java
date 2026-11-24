package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.KnowledgeState;
import com.example.english_app.entity.enums.KnowledgeComponentType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface KnowledgeStateRepository extends JpaRepository<KnowledgeState, Long> {

    Optional<KnowledgeState> findByStudentIdAndKcTypeAndKcKey(Long studentId, KnowledgeComponentType kcType,
                                                              String kcKey);

    List<KnowledgeState> findByStudentIdAndKcType(Long studentId, KnowledgeComponentType kcType);

    List<KnowledgeState> findByStudentIdOrderByKcTypeAscKcKeyAsc(Long studentId);
}
