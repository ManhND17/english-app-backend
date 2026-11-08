package com.example.english_app.service.classroom;

import com.example.english_app.entity.enums.ContentScope;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.AssignmentRepository;
import com.example.english_app.repository.classroom.CourseWeekActivityRepository;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.user.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CourseContentAccess {

    private final AssignmentRepository assignmentRepository;
    private final CourseWeekActivityRepository courseWeekActivityRepository;
    private final TeachingMaterialRepository teachingMaterialRepository;
    private final UserRepository userRepository;

    @Autowired
    public CourseContentAccess(
            AssignmentRepository assignmentRepository,
            CourseWeekActivityRepository courseWeekActivityRepository,
            TeachingMaterialRepository teachingMaterialRepository,
            UserRepository userRepository) {
        this.assignmentRepository = assignmentRepository;
        this.courseWeekActivityRepository = courseWeekActivityRepository;
        this.teachingMaterialRepository = teachingMaterialRepository;
        this.userRepository = userRepository;
    }

    public CourseContentAccess(AssignmentRepository assignmentRepository, UserRepository userRepository) {
        this(assignmentRepository, null, null, userRepository);
    }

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

    public void requireAssigned(Long studentId, ContentScope scope, ModuleType moduleType, Long refId) {
        if (!usable(studentId, scope, moduleType, refId)) {
            throw ErrorCode.ASSIGNMENT_CONTENT_UNAVAILABLE.toException();
        }
    }

    public boolean currentUserManagesContent() {
        return hasRole("ROLE_ADMIN") || hasRole("ROLE_TEACHER");
    }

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
