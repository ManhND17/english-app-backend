package com.example.english_app.repository.classroom;

import com.example.english_app.entity.classroom.CourseWeek;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CourseWeekRepository extends JpaRepository<CourseWeek, Long> {

    List<CourseWeek> findByCourseIdOrderByWeekNumberAsc(Long courseId);

    long countByCourseId(Long courseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cw FROM CourseWeek cw WHERE cw.course.id = :courseId ORDER BY cw.weekNumber ASC")
    List<CourseWeek> findByCourseIdForUpdate(@Param("courseId") Long courseId);

    Optional<CourseWeek> findByCourseIdAndWeekNumber(Long courseId, Short weekNumber);

    boolean existsByCourseIdAndWeekNumber(Long courseId, Short weekNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT cw FROM CourseWeek cw WHERE cw.id = :id")
    Optional<CourseWeek> findByIdForUpdate(@Param("id") Long id);
}

