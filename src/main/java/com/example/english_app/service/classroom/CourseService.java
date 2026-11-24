package com.example.english_app.service.classroom;


import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.entity.enums.ClassStudentStatus;
import com.example.english_app.dto.request.classroom.CourseRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.CourseResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.exception.ErrorCode;
import org.springframework.transaction.annotation.Transactional;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.admin.AdminAuditService;

import lombok.RequiredArgsConstructor;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CourseService {
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseStudentRepository courseStudentRepository;
    private final ClassroomMapper classroomMapper;
    private final CourseAccessService courseAccessService;
    private final ClassroomProperties classroomProperties;
    private final EnrollmentLifecycleService enrollmentLifecycleService;
    private final AdminAuditService adminAuditService;

    /** One course for its teacher or an admin (course detail/edit pages). */
    public CourseResponse getCourse(Long actorId, Long id) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireTeacherOrAdmin(actorId, course);
        return classroomMapper.toCourseResponse(course);
    }

    /** One course for the admin's course page; the controller already requires the ADMIN role. */
    public CourseResponse getCourseForAdmin(Long id) {
        return classroomMapper.toCourseResponse(courseRepository.findById(id)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException()));
    }

    @Transactional
    public CourseResponse createCourse(CourseRequest request) {
        if (request.getRequiredPlan() == PlanName.BASIC) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Loại khóa học chỉ nhận PREMIUM hoặc PRO_MAX");
        }
        User teacher = userRepository.findById(request.getTeacherId())
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        if (teacher.getRole() != Role.TEACHER) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }

        Course course = Course.builder()
                .name(request.getName())
                .teacher(teacher)
                .description(request.getDescription())
                .cefrTarget(request.getCefrTarget())
                .requiredPlan(request.getRequiredPlan() != null ? request.getRequiredPlan() : PlanName.PREMIUM)
                .maxStudents(request.getMaxStudents() != null
                        ? request.getMaxStudents()
                        : (short) classroomProperties.getDefaultMaxStudents())
                .status(request.getStatus() != null ? request.getStatus() : CourseStatus.DRAFT)
                .enrollmentOpenAt(request.getEnrollmentOpenAt())
                .enrollmentCloseAt(request.getEnrollmentCloseAt())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .isActive(request.getIsActive() != null ? request.getIsActive() : true)
                .shortDescription(blankToNull(request.getShortDescription()))
                .thumbnailUrl(blankToNull(request.getThumbnailUrl()))
                .isFeatured(Boolean.TRUE.equals(request.getIsFeatured()))
                .featuredOrder(Boolean.TRUE.equals(request.getIsFeatured()) ? request.getFeaturedOrder() : null)
                .build();

        Course saved = courseRepository.save(course);
        adminAuditService.record(AdminAuditAction.COURSE_CREATED, saved.getId(), saved.getName(),
                "GV #" + teacher.getId() + " · " + saved.getStatus());
        return classroomMapper.toCourseResponse(saved);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Transactional
    public CourseResponse updateCourse(Long id, CourseRequest request) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        if (request.getRequiredPlan() == PlanName.BASIC) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Loại khóa học chỉ nhận PREMIUM hoặc PRO_MAX");
        }

        if (request.getName() != null)
            course.setName(request.getName());
        if (request.getDescription() != null)
            course.setDescription(request.getDescription());
        if (request.getCefrTarget() != null)
            course.setCefrTarget(request.getCefrTarget());
        if (request.getRequiredPlan() != null)
            course.setRequiredPlan(request.getRequiredPlan());
        if (request.getMaxStudents() != null)
            course.setMaxStudents(request.getMaxStudents());
        if (request.getStatus() != null)
            course.setStatus(request.getStatus());
        if (request.getEnrollmentOpenAt() != null)
            course.setEnrollmentOpenAt(request.getEnrollmentOpenAt());
        if (request.getEnrollmentCloseAt() != null)
            course.setEnrollmentCloseAt(request.getEnrollmentCloseAt());
        if (request.getIsActive() != null) {
            if (!request.getIsActive() && Boolean.TRUE.equals(course.getIsActive())) {
                requireNoActiveStudents(id);
            }
            course.setIsActive(request.getIsActive());
        }
        if (request.getStartDate() != null)
            course.setStartDate(request.getStartDate());
        if (request.getEndDate() != null)
            course.setEndDate(request.getEndDate());
        if (request.getShortDescription() != null)
            course.setShortDescription(blankToNull(request.getShortDescription()));
        if (request.getThumbnailUrl() != null)
            course.setThumbnailUrl(blankToNull(request.getThumbnailUrl()));
        if (request.getIsFeatured() != null) {
            course.setIsFeatured(request.getIsFeatured());
            if (!request.getIsFeatured()) {
                course.setFeaturedOrder(null);
            }
        }
        if (request.getFeaturedOrder() != null && Boolean.TRUE.equals(course.getIsFeatured()))
            course.setFeaturedOrder(request.getFeaturedOrder());

        if (request.getTeacherId() != null) {
            User teacher = userRepository.findById(request.getTeacherId())
                    .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
            if (teacher.getRole() != Role.TEACHER) throw ErrorCode.INVALID_REQUEST.toException();
            course.setTeacher(teacher);
        }
        Course saved = courseRepository.save(course);
        cancelPendingIfCourseNoLongerEligible(saved);
        adminAuditService.record(AdminAuditAction.COURSE_UPDATED, saved.getId(), saved.getName(),
                request.getTeacherId() != null ? "GV #" + saved.getTeacher().getId() : null);
        return classroomMapper.toCourseResponse(saved);
    }

    /**
     * The one rule for turning a course off, whichever endpoint does it: not while students are still ACTIVE in it
     * (they would lose access without being told); students who left or are suspended do not block it.
     */
    private void requireNoActiveStudents(Long courseId) {
        if (courseStudentRepository.existsByCourseIdAndStatus(courseId, ClassStudentStatus.ACTIVE)) {
            throw ErrorCode.COURSE_HAS_STUDENTS.toException();
        }
    }

    @Transactional
    public CourseResponse updateStatus(Long id, CourseStatus status) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        CourseStatus previous = course.getStatus();
        course.setStatus(status);
        Course saved = courseRepository.save(course);
        cancelPendingIfCourseNoLongerEligible(saved);
        adminAuditService.record(AdminAuditAction.COURSE_STATUS_CHANGED, saved.getId(), saved.getName(),
                previous + " → " + status);
        return classroomMapper.toCourseResponse(saved);
    }

    @Transactional
    public CourseResponse activate(Long id) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());

        course.setIsActive(true);

        Course saved = courseRepository.save(course);
        adminAuditService.record(AdminAuditAction.COURSE_ACTIVATED, saved.getId(), saved.getName(), null);
        return classroomMapper.toCourseResponse(saved);
    }

    @Transactional
    public CourseResponse deactivate(Long id) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());

        requireNoActiveStudents(id);
        course.setIsActive(false);

        Course saved = courseRepository.save(course);
        enrollmentLifecycleService.cancelPendingForCourse(
                saved, null, EnrollmentLifecycleService.REASON_COURSE_CLOSED);
        adminAuditService.record(AdminAuditAction.COURSE_DEACTIVATED, saved.getId(), saved.getName(), null);
        return classroomMapper.toCourseResponse(saved);
    }

    private void cancelPendingIfCourseNoLongerEligible(Course course) {
        LocalDate today = LocalDate.now(AppTimeZone.ZONE);
        boolean closedByState = !Boolean.TRUE.equals(course.getIsActive())
                || (course.getStatus() != CourseStatus.ENROLLING && course.getStatus() != CourseStatus.IN_PROGRESS);
        boolean closedByDate = (course.getEndDate() != null && today.isAfter(course.getEndDate()))
                || (course.getEnrollmentCloseAt() != null && today.isAfter(course.getEnrollmentCloseAt()))
                || (course.getStatus() == CourseStatus.IN_PROGRESS && course.getEnrollmentCloseAt() == null
                    && course.weekOn(today) != null
                    && course.weekOn(today) > classroomProperties.getEnrollment().getLateJoinWeeks());
        if (closedByState || closedByDate) {
            enrollmentLifecycleService.cancelPendingForCourse(
                    course, null, EnrollmentLifecycleService.REASON_COURSE_CLOSED);
            return;
        }
        int maxStudents = course.getMaxStudents() != null
                ? course.getMaxStudents().intValue()
                : classroomProperties.getDefaultMaxStudents();
        long activeCount = courseStudentRepository.countByCourseIdAndStatus(course.getId(), ClassStudentStatus.ACTIVE);
        if (activeCount >= maxStudents) {
            enrollmentLifecycleService.waitlistPendingForCourse(
                    course, null, EnrollmentLifecycleService.REASON_COURSE_FULL);
        }
    }

    @Transactional
    public void deleteCourse(Long id) {
        Course course = courseRepository.findByIdForUpdate(id)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        if (courseRepository.hasDependentData(id)) {
            throw ErrorCode.CLASSROOM_RESOURCE_IN_USE.toException();
        }
        courseRepository.delete(course);
        adminAuditService.record(AdminAuditAction.COURSE_DELETED, id, course.getName(), null);
    }

    public PageResponse<CourseResponse> getAllCourses(Pageable pageable) {
        Page<Course> coursePage = courseRepository.findAll(pageable);

        return PageResponse.of(coursePage.map(classroomMapper::toCourseResponse));
    }

    public PageResponse<CourseResponse> getCoursesByTeacher(Long teacherId, Pageable pageable) {
        Page<Course> coursePage = courseRepository.findAllByTeacherId(teacherId, pageable);

        return PageResponse.of(coursePage.map(classroomMapper::toCourseResponse));
    }

}
