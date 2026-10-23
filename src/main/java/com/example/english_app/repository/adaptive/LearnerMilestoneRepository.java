package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.LearnerMilestone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface LearnerMilestoneRepository extends JpaRepository<LearnerMilestone, Long> {

    List<LearnerMilestone> findByStudentIdOrderByAchievedAtDescIdDesc(Long studentId);

    /** Milestones reached in [from, to), newest first: the teacher's day view. */
    List<LearnerMilestone> findByStudentIdAndAchievedAtGreaterThanEqualAndAchievedAtLessThanOrderByAchievedAtDescIdDesc(
            Long studentId, LocalDateTime from, LocalDateTime to);
}
