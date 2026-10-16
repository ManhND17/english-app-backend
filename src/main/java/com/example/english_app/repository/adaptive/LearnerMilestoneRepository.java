package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.LearnerMilestone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LearnerMilestoneRepository extends JpaRepository<LearnerMilestone, Long> {

    List<LearnerMilestone> findByStudentIdOrderByAchievedAtDescIdDesc(Long studentId);
}
