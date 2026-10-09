package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.RoadmapVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RoadmapVersionRepository extends JpaRepository<RoadmapVersion, Long> {

    boolean existsByStudentIdAndRoadmapVersion(Long studentId, Integer roadmapVersion);

    Optional<RoadmapVersion> findByStudentIdAndRoadmapVersion(Long studentId, Integer roadmapVersion);

    List<RoadmapVersion> findByStudentIdOrderByRoadmapVersionDesc(Long studentId);

    List<RoadmapVersion> findByStudentIdAndSupersededAtIsNull(Long studentId);
}
