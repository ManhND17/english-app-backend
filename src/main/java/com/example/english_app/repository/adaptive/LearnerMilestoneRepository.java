package com.example.english_app.repository.adaptive;

import com.example.english_app.entity.adaptive.LearnerMilestone;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface LearnerMilestoneRepository extends JpaRepository<LearnerMilestone, Long> {

    List<LearnerMilestone> findByStudentIdOrderByAchievedAtDescIdDesc(Long studentId);

    /** Milestones reached in [from, to), newest first: the teacher's day view. */
    List<LearnerMilestone> findByStudentIdAndAchievedAtGreaterThanEqualAndAchievedAtLessThanOrderByAchievedAtDescIdDesc(
            Long studentId, LocalDateTime from, LocalDateTime to);

    /** Milestones of several students reached in [from, to), newest first: the teachers' learning log. */
    Page<LearnerMilestone> findByStudentIdInAndAchievedAtGreaterThanEqualAndAchievedAtLessThanOrderByAchievedAtDescIdDesc(
            Collection<Long> studentIds, LocalDateTime from, LocalDateTime to, Pageable pageable);
}
