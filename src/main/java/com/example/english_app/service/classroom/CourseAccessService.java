package com.example.english_app.service.classroom;

import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.CourseStudent;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Centralizes authorization rules that depend on persisted course relationships. */
@Service
@RequiredArgsConstructor
public class CourseAccessService {
    private final UserRepository userRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final PlanAccessService planAccessService;

    public User requireTeacherOrAdmin(Long actorId, Course course) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        if (actor.getRole() != Role.ADMIN
                && (actor.getRole() != Role.TEACHER || !course.getTeacher().getId().equals(actorId))) {
            throw ErrorCode.COURSE_ACCESS_DENIED.toException();
        }
        return actor;
    }

    /**
     * Running a course is the admin's job: its roadmap (syllabus), materials and enrollment. The course's teacher
     * only reads them and teaches (assignments, grading).
     */
    public User requireAdmin(Long actorId) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        if (actor.getRole() != Role.ADMIN) {
            throw ErrorCode.COURSE_ACCESS_DENIED.toException();
        }
        return actor;
    }

    /**
     * Changing a roadmap lesson or a material: an admin changes anything; the course's teacher changes only what they
     * added themselves, never what the admin (or a former teacher) added. {@code ownerId} null = added by an admin.
     */
    public User requireOwnerOrAdmin(Long actorId, Course course, Long ownerId) {
        User actor = requireTeacherOrAdmin(actorId, course);
        if (actor.getRole() != Role.ADMIN && (ownerId == null || !ownerId.equals(actorId))) {
            throw ErrorCode.COURSE_ACCESS_DENIED.toException();
        }
        return actor;
    }

    /** Assignments and grading belong to the course's own teacher only; admins are intentionally excluded. */
    public User requireCourseTeacher(Long actorId, Course course) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        if (actor.getRole() != Role.TEACHER || !course.getTeacher().getId().equals(actorId)) {
            throw ErrorCode.COURSE_ACCESS_DENIED.toException();
        }
        return actor;
    }

    /**
     * The single gate for a student's course access: an active course, an ACTIVE enrollment, and a current plan
     * that covers the course tier. Content closes the moment the plan lapses; the seat itself is released later
     * by ClassPlanExpiryService.
     */
    public CourseStudent requireActiveStudent(Long studentId, Course course) {
        if (!Boolean.TRUE.equals(course.getIsActive())) {
            throw ErrorCode.COURSE_ACCESS_DENIED.toException();
        }
        CourseStudent enrollment = courseStudentRepository
                .findByCourseIdAndStudentId(course.getId(), studentId)
                .orElseThrow(() -> ErrorCode.STUDENT_NOT_IN_COURSE.toException());
        if (enrollment.getStatus() != ClassStudentStatus.ACTIVE) {
            throw ErrorCode.STUDENT_NOT_IN_COURSE.toException();
        }
        if (!planAccessService.canAttend(studentId, course.getRequiredPlan())) {
            throw ErrorCode.STUDENT_PLAN_TOO_LOW.toException();
        }
        return enrollment;
    }

    /** Whether the actor sees every course's assignments and grades (admins), not only their own courses'. */
    public boolean seesEveryCourse(Long actorId) {
        return userRepository.findById(actorId).map(actor -> actor.getRole() == Role.ADMIN).orElse(false);
    }

    /**
     * Learner-wide data (progress, streak, roadmap) of a student: admins, or a teacher with the student ACTIVE in
     * one of their courses. Assignments and grades stay per course and use requireCourseTeacher instead.
     */
    public void requireStudentViewer(Long actorId, Long studentId) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (actor.getRole() != Role.TEACHER) {
            throw ErrorCode.COURSE_ACCESS_DENIED.toException();
        }
        if (!courseStudentRepository.existsByStudentIdAndStatusAndCourseTeacherId(
                studentId, ClassStudentStatus.ACTIVE, actorId)) {
            throw ErrorCode.COURSE_ACCESS_DENIED.toException();
        }
    }

    public void requireCourseViewer(Long actorId, Course course) {
        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
        if (actor.getRole() == Role.ADMIN) {
            return;
        }
        if (actor.getRole() == Role.TEACHER && course.getTeacher().getId().equals(actorId)) {
            return;
        }
        if (actor.getRole() == Role.STUDENT) {
            requireActiveStudent(actorId, course);
            return;
        }
        throw ErrorCode.COURSE_ACCESS_DENIED.toException();
    }
}
