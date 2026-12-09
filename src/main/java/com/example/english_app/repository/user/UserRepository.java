package com.example.english_app.repository.user;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    Optional<User> findByEmail(String email);

    @Query("SELECT u.id FROM User u WHERE u.role = :role AND u.isActive = true AND u.deletedAt IS NULL")
    List<Long> findActiveIdsByRole(@Param("role") Role role);

    @Query("SELECT u.id FROM User u WHERE u.id IN :ids AND u.isActive = true AND u.deletedAt IS NULL")
    List<Long> findActiveIdsByIdIn(@Param("ids") Collection<Long> ids);

    /** Active, non-deleted users of a role, ordered by name — for the admin chat contact list. */
    @Query("SELECT u FROM User u WHERE u.role = :role AND u.isActive = true AND u.deletedAt IS NULL "
            + "ORDER BY u.fullName")
    List<User> findActiveByRole(@Param("role") Role role);

    /** Active students holding one of the given plans right now — for the admin chat contact list. */
    @Query("SELECT DISTINCT u FROM User u WHERE u.role = com.example.english_app.entity.enums.Role.STUDENT "
            + "AND u.isActive = true AND u.deletedAt IS NULL "
            + "AND EXISTS (SELECT 1 FROM UserSubscription us WHERE us.user.id = u.id "
            + "    AND us.plan.name IN :plans "
            + "    AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE "
            + "    AND us.endDate > :now) "
            + "ORDER BY u.fullName")
    List<User> findActiveStudentsWithPlan(@Param("plans") Collection<PlanName> plans,
            @Param("now") LocalDateTime now);

    /** Students who signed up in [from, to). */
    @Query("SELECT u.id FROM User u WHERE u.role = com.example.english_app.entity.enums.Role.STUDENT "
            + "AND u.createdAt >= :from AND u.createdAt < :to")
    List<Long> findStudentIdsCreatedBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("SELECT COUNT(u) FROM User u WHERE u.role = :role AND u.isActive = true AND u.deletedAt IS NULL")
    long countActiveByRole(@Param("role") Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u.id FROM User u WHERE u.role = :role AND u.isActive = true AND u.deletedAt IS NULL ORDER BY u.id")
    List<Long> lockActiveIdsByRole(@Param("role") Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.email = :email")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    @Query("SELECT u.tokenVersion FROM User u WHERE u.id = :id AND u.isActive = true AND u.deletedAt IS NULL")
    Optional<Integer> findActiveTokenVersion(@Param("id") Long id);

    @Query("SELECT u FROM User u WHERE u.deletedAt IS NULL AND " +
            "(:role IS NULL OR u.role = :role) AND " +
            "(:isActive IS NULL OR u.isActive = :isActive) AND " +
            "(:keyword IS NULL OR " +
            "CAST(u.id AS string) LIKE CONCAT('%', CAST(:keyword AS String), '%') OR " +
            "LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')) OR " +
            "LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')) OR " +
            "LOWER(u.phone) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')))")
    Page<User> searchUsers(@Param("keyword") String keyword, @Param("role") Role role,
            @Param("isActive") Boolean isActive, Pageable pageable);

    /** One row per (role, isActive) pair of non-deleted accounts: {role, isActive, count}. */
    @Query("SELECT u.role, u.isActive, COUNT(u) FROM User u WHERE u.deletedAt IS NULL GROUP BY u.role, u.isActive")
    List<Object[]> countByRoleAndActive();

    @Query("SELECT u FROM User u WHERE u.role = :role AND u.isActive = true AND u.deletedAt IS NULL AND " +
            "(:keyword IS NULL OR " +
            "CAST(u.id AS string) LIKE CONCAT('%', CAST(:keyword AS String), '%') OR " +
            "LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')) OR " +
            "LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%'))) AND " +
            "(:anyPlan = true OR EXISTS (SELECT 1 FROM UserSubscription us WHERE us.user.id = u.id " +
            "    AND us.plan.name IN :plans " +
            "    AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE " +
            "    AND us.endDate > :now)) AND " +
            "NOT EXISTS (SELECT 1 FROM CourseStudent cs WHERE cs.course.id = :courseId AND cs.student.id = u.id " +
            "    AND cs.status = com.example.english_app.entity.enums.CourseStudentStatus.ACTIVE)")
    Page<User> searchEnrollmentCandidates(@Param("keyword") String keyword, @Param("role") Role role,
            @Param("anyPlan") boolean anyPlan, @Param("plans") Collection<PlanName> plans,
            @Param("now") LocalDateTime now,
            @Param("courseId") Long courseId, Pageable pageable);

    @Query(value = "SELECT EXISTS (SELECT 1 FROM demo_seed_accounts WHERE user_id = :userId)", nativeQuery = true)
    boolean isDemoSeeded(@Param("userId") Long userId);
}
