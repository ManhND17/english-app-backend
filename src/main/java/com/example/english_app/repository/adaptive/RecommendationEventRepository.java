package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.RecommendationEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface RecommendationEventRepository extends JpaRepository<RecommendationEvent, Long> {

    List<RecommendationEvent> findByPlanItemIdInAndCompletedAtIsNull(Collection<Long> planItemIds);
}
