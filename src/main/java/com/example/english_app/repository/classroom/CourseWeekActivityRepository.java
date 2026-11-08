package com.example.english_app.repository.classroom;

import com.example.english_app.entity.classroom.CourseWeekActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CourseWeekActivityRepository extends JpaRepository<CourseWeekActivity, Long> {

    List<CourseWeekActivity> findByWeekIdOrderByDayOfWeekAscSortOrderAsc(Long weekId);

    List<CourseWeekActivity> findByWeekIdInOrderByDayOfWeekAscSortOrderAscIdAsc(List<Long> weekIds);

    List<CourseWeekActivity> findByWeekIdAndDayOfWeekOrderBySortOrderAscIdAsc(Long weekId, Short dayOfWeek);

    Optional<CourseWeekActivity> findByAssignmentId(Long assignmentId);

    long countByWeekId(Long weekId);
}

