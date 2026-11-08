package com.example.english_app.service.classroom;

import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * The two content libraries (weekly_course_design 4.0): the shared library (SYSTEM) is open to every learner; the
 * course library (COURSE) reaches a learner through an open assignment, a published weekly learning plan activity,
 * or course teaching materials of a course they are ACTIVE in. Teachers and admins see both.
 */
@Service
@RequiredArgsConstructor
public class CourseContentAccess {

    private final AssignmentRepository assignmentRepository;
    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final TeachingMaterialRepository teachingMaterialRepository;
    private final UserRepository userRepository;

    public CourseContentAccess(AssignmentRepository assignmentRepository, UserRepository userRepository) {
        this(assignmentRepository, null, null, userRepository);
    }

    /** Whether the student may open the item: shared library, or accessible via assignment, learning plan, or materials. */
    public boolean usable(Long studentId, ContentScope scope, ModuleType moduleType, Long refId) {
        if (scope == null || scope == ContentScope.SYSTEM) return true;
        if (studentId == null || refId == null) return false;
        if (assignmentRepository != null && assignmentRepository.existsByStudentIdAndModuleTypeAndRefId(studentId, moduleType, refId)) {
            return true;
        }
        if (courseWeekActivityRepository != null && courseWeekActivityRepository.existsInPublishedWeeksForStudent(studentId, refId)) {
            return true;
        }
        return teachingMaterialRepository != null && teachingMaterialRepository.existsForStudent(studentId, refId);
    }

    /** As {@link #usable}, else 404-like {@code ASSIGNMENT_CONTENT_UNAVAILABLE}: the item is not shown to exist. */
    public void requireAssigned(Long studentId, ContentScope scope, ModuleType moduleType, Long refId) {
        if (!usable(studentId, scope, moduleType, refId)) {
            throw ErrorCode.ASSIGNMENT_CONTENT_UNAVAILABLE.toException();
        }
    }

    /** Teachers and admins author and pick content from both libraries. */
    public boolean currentUserManagesContent() {
        return hasRole("ROLE_ADMIN") || hasRole("ROLE_TEACHER");
    }

    /** The signed-in student's id; null for anyone else (teachers, admins, anonymous). */
    public Long currentStudentId() {
        if (!hasRole("ROLE_STUDENT")) return null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return userRepository.findByEmail(auth.getName()).map(u -> u.getId()).orElse(null);
    }

    private static boolean hasRole(String role) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
    }
}
