package com.example.english_app.repository.classroom;

import com.example.english_app.entity.classroom.CourseReview;
import com.example.english_app.entity.enums.CourseReviewPeriodType;
import com.example.english_app.entity.enums.CourseReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CourseReviewRepository extends JpaRepository<CourseReview, Long> {

    Optional<CourseReview> findByCourseIdAndStudentIdAndPeriodTypeAndPeriodIndex(
            Long courseId, Long studentId, CourseReviewPeriodType periodType, Short periodIndex);

    boolean existsByCourseIdAndStudentIdAndPeriodTypeAndPeriodIndex(
            Long courseId, Long studentId, CourseReviewPeriodType periodType, Short periodIndex);

    List<CourseReview> findByCourseIdAndPeriodTypeAndPeriodIndexOrderByStudentIdAsc(
            Long courseId, CourseReviewPeriodType periodType, Short periodIndex);

    List<CourseReview> findByCourseIdOrderByPeriodTypeAscPeriodIndexAscStudentIdAsc(Long courseId);

    List<CourseReview> findByCourseTeacherIdAndStatusInOrderByDueAtAsc(
            Long teacherId, Collection<CourseReviewStatus> statuses);

    List<CourseReview> findByCourseIdAndStatusIn(Long courseId, Collection<CourseReviewStatus> statuses);

    @Query("SELECT COUNT(r) FROM CourseReview r WHERE r.course.id IN :courseIds AND r.status IN :statuses "
            + "AND r.dueAt < :before")
    long countByCourseIdsAndStatusInDueBefore(@Param("courseIds") Collection<Long> courseIds,
            @Param("statuses") Collection<CourseReviewStatus> statuses, @Param("before") LocalDateTime before);

    @Query("SELECT r FROM CourseReview r WHERE r.status IN :statuses AND r.dueAt < :now AND r.overdueNotifiedAt IS NULL")
    List<CourseReview> findOverdueUnnotifiedReviews(
            @Param("statuses") Collection<CourseReviewStatus> statuses,
            @Param("now") LocalDateTime now);

    @Query("SELECT r FROM CourseReview r WHERE r.status IN :statuses AND r.dueAt < :now ORDER BY r.dueAt ASC")
    List<CourseReview> findAllOverdueReviews(
            @Param("statuses") Collection<CourseReviewStatus> statuses,
            @Param("now") LocalDateTime now);

    List<CourseReview> findByCourseIdAndStudentIdAndStatusOrderByPublishedAtDesc(
            Long courseId, Long studentId, CourseReviewStatus status);

    List<CourseReview> findByStudentIdAndStatusOrderByPublishedAtDesc(
            Long studentId, CourseReviewStatus status);
}
