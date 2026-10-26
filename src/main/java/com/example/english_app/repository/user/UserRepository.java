package com.example.english_app.repository.user;

import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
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

    /** Ids of the usable accounts with this role: active and not deleted (announcement recipients). */
    @Query("SELECT u.id FROM User u WHERE u.role = :role AND u.isActive = true AND u.deletedAt IS NULL")
    List<Long> findActiveIdsByRole(@Param("role") Role role);

    @Query("SELECT COUNT(u) FROM User u WHERE u.role = :role AND u.isActive = true AND u.deletedAt IS NULL")
    long countActiveByRole(@Param("role") Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.email = :email")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    boolean existsByEmail(String email);

    /** Current token version of an active account; empty when the account is missing or disabled. */
    @Query("SELECT u.tokenVersion FROM User u WHERE u.id = :id AND u.isActive = true")
    Optional<Integer> findActiveTokenVersion(@Param("id") Long id);

    /** Deleted accounts (anonymous rows kept for billing history) are not listed. */
    @Query("SELECT u FROM User u WHERE u.deletedAt IS NULL AND " +
            "(:role IS NULL OR u.role = :role) AND " +
            "(:keyword IS NULL OR " +
            "CAST(u.id AS string) LIKE CONCAT('%', CAST(:keyword AS String), '%') OR " +
            "LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')) OR " +
            "LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')) OR " +
            "LOWER(u.phone) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')))")
    Page<User> searchUsers(@Param("keyword") String keyword, @Param("role") Role role, Pageable pageable);

    /**
     * Active students not yet enrolled in the course who may join it: everyone when {@code anyPlan}, otherwise
     * only holders of an unexpired plan in {@code plans}. A null keyword returns all of them.
     */
    @Query("SELECT u FROM User u WHERE u.role = :role AND u.isActive = true AND " +
            "(:keyword IS NULL OR " +
            "CAST(u.id AS string) LIKE CONCAT('%', CAST(:keyword AS String), '%') OR " +
            "LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%')) OR " +
            "LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:keyword AS String), '%'))) AND " +
            "(:anyPlan = true OR EXISTS (SELECT 1 FROM UserSubscription us WHERE us.user.id = u.id " +
            "    AND us.plan.name IN :plans " +
            "    AND us.status = com.example.english_app.entity.enums.SubscriptionStatus.ACTIVE " +
            "    AND us.endDate > :now)) AND " +
            "NOT EXISTS (SELECT 1 FROM CourseStudent cs WHERE cs.course.id = :courseId AND cs.student.id = u.id)")
    Page<User> searchEnrollmentCandidates(@Param("keyword") String keyword, @Param("role") Role role,
            @Param("anyPlan") boolean anyPlan, @Param("plans") Collection<PlanName> plans,
            @Param("now") LocalDateTime now,
            @Param("courseId") Long courseId, Pageable pageable);
}
