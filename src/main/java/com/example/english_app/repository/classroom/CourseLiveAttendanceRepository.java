package com.example.english_app.repository.classroom;

import com.example.english_app.entity.classroom.CourseLiveAttendance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CourseLiveAttendanceRepository extends JpaRepository<CourseLiveAttendance, Long> {

    Optional<CourseLiveAttendance> findByActivityIdAndStudentId(Long activityId, Long studentId);

    List<CourseLiveAttendance> findByActivityId(Long activityId);

    List<CourseLiveAttendance> findByActivityIdIn(List<Long> activityIds);

    boolean existsByActivityIdAndStudentId(Long activityId, Long studentId);

    List<CourseLiveAttendance> findByStudentIdAndActivityIdIn(Long studentId, java.util.Collection<Long> activityIds);

    long countByActivityId(Long activityId);
}
