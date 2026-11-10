package com.example.english_app.service.classroom;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.config.ClassroomProperties;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.CourseCatalogItemResponse;
import com.example.english_app.entity.adaptive.LearnerProfile;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.EnrollmentRequest;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseCtaAction;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.adaptive.LearnerProfileRepository;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.classroom.EnrollmentRequestRepository;
import com.example.english_app.repository.onboarding.OnboardingRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CourseCatalogServiceTest {

    @Mock private CourseRepository courseRepository;
    @Mock private CourseStudentRepository courseStudentRepository;
    @Mock private EnrollmentRequestRepository enrollmentRequestRepository;
    @Mock private UserRepository userRepository;
    @Mock private PlanAccessService planAccessService;
    @Mock private LearnerProfileRepository learnerProfileRepository;
    @Mock private OnboardingRepository onboardingRepository;

    private CourseCatalogService service;
    private LocalDate today;
    private User teacher;
    private User student;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(AppTimeZone.ZONE);
        EnrollmentEligibilityService eligibility = new EnrollmentEligibilityService(courseStudentRepository,
                enrollmentRequestRepository, planAccessService, learnerProfileRepository, onboardingRepository,
                new ClassroomProperties());
        service = new CourseCatalogService(courseRepository, courseStudentRepository, userRepository,
                planAccessService, eligibility);
        teacher = User.builder().id(2L).fullName("John").email("secret@example.com").role(Role.TEACHER).build();
        student = User.builder().id(10L).role(Role.STUDENT).isActive(true).build();
        lenient().when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        lenient().when(learnerProfileRepository.findById(10L))
                .thenReturn(Optional.of(LearnerProfile.builder().studentId(10L).cefrLevel(CefrLevel.B1).build()));
        lenient().when(courseStudentRepository.findActiveCourseIdsByStudentId(10L)).thenReturn(List.of());
    }

    @Test
    void basicStudentSeesPromotedCoursesWithUpgradeCtaAndNoTeacherEmail() {
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.BASIC);
        Course c = course(1L, PlanName.PRO_MAX, CourseStatus.ENROLLING, 10);
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(c));
        stubNoRequests();

        CourseCatalogItemResponse item = service.getCatalog(10L, PageRequest.of(0, 10)).getContent().getFirst();

        assertThat(item.isPlanEligible()).isFalse();
        assertThat(item.getCta().getAction()).isEqualTo(CourseCtaAction.UPGRADE_PLAN);
        assertThat(item.getCta().getLabel()).isEqualTo("Nâng cấp gói Pro Max để đăng ký");
        assertThat(item.getTeacher().getFullName()).isEqualTo("John");
        assertThat(item.toString()).doesNotContain("secret@example.com");
    }

    @Test
    void basicStudentOnPremiumCourseIsAskedToUpgradeToPremium() {
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.BASIC);
        when(courseRepository.findEligibleForEnrollmentWithTeacher())
                .thenReturn(List.of(course(1L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10)));
        stubNoRequests();

        assertThat(service.getCatalog(10L, PageRequest.of(0, 10)).getContent().getFirst().getCta().getLabel())
                .isEqualTo("Nâng cấp gói Premium để đăng ký");
    }

    @Test
    void eligibleStudentGetsEnrollCtaAndFullCourseIsNotAvailable() {
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PRO_MAX);
        Course open = course(1L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10);
        Course full = course(2L, PlanName.PREMIUM, CourseStatus.ENROLLING, 2);
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(full, open));
        when(courseStudentRepository.countActiveByCourseIds(anyCollection()))
                .thenReturn(List.of(new CourseStudentRepository.CourseCount(2L, 2L)));
        when(enrollmentRequestRepository.findByStudentIdAndCourseIdInOrderByIdDesc(any(), anyCollection()))
                .thenReturn(List.of());

        List<CourseCatalogItemResponse> items = service.getCatalog(10L, PageRequest.of(0, 10)).getContent();

        // Full course sorted after the open one.
        assertThat(items).extracting(CourseCatalogItemResponse::getId).containsExactly(1L, 2L);
        assertThat(items.get(0).getCta().getAction()).isEqualTo(CourseCtaAction.REQUEST_ENROLLMENT);
        assertThat(items.get(1).isFull()).isTrue();
        assertThat(items.get(1).getCta().getAction()).isEqualTo(CourseCtaAction.NOT_AVAILABLE);
        assertThat(items.get(1).getCta().getLabel()).isEqualTo("Khóa học đã đủ chỗ");
    }

    @Test
    void proMaxStudentCanEnrollInEveryPlanTier() {
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PRO_MAX);
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(
                course(1L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10),
                course(2L, PlanName.PRO_MAX, CourseStatus.ENROLLING, 10)));
        stubNoRequests();

        List<CourseCatalogItemResponse> items = service.getCatalog(10L, PageRequest.of(0, 10)).getContent();

        assertThat(items).extracting(i -> i.getCta().getAction())
                .containsOnly(CourseCtaAction.REQUEST_ENROLLMENT);
        assertThat(items).allSatisfy(i -> assertThat(i.isPlanEligible()).isTrue());
    }

    @Test
    void waitlistedOrPendingRequestYieldsViewRequestCta() {
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);
        Course c = course(1L, PlanName.PREMIUM, CourseStatus.ENROLLING, 2);
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(c));
        when(courseStudentRepository.countActiveByCourseIds(anyCollection()))
                .thenReturn(List.of(new CourseStudentRepository.CourseCount(1L, 2L)));
        when(enrollmentRequestRepository.findByStudentIdAndCourseIdInOrderByIdDesc(any(), anyCollection()))
                .thenReturn(List.of(request(7L, c, EnrollmentRequestStatus.WAITLISTED)));

        CourseCatalogItemResponse item = service.getCatalog(10L, PageRequest.of(0, 10)).getContent().getFirst();

        assertThat(item.getRequestStatus()).isEqualTo("WAITLISTED");
        assertThat(item.getRequestId()).isEqualTo(7L);
        assertThat(item.getCta().getAction()).isEqualTo(CourseCtaAction.VIEW_REQUEST);
        assertThat(item.getCta().getLabel()).isEqualTo("Bạn đang trong danh sách chờ");
    }

    @Test
    void hidesDraftEndedClosedAndAlreadyEnrolledCoursesButShowsUpcoming() {
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);
        when(courseStudentRepository.findActiveCourseIdsByStudentId(10L)).thenReturn(List.of(5L));
        Course closed = course(2L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10);
        closed.setEnrollmentCloseAt(today.minusDays(1));
        Course upcoming = course(3L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10);
        upcoming.setEnrollmentOpenAt(today.plusDays(3));
        Course member = course(5L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10);
        Course inactiveDraft = course(6L, PlanName.PREMIUM, CourseStatus.DRAFT, 10);
        when(courseRepository.findEligibleForEnrollmentWithTeacher())
                .thenReturn(List.of(closed, upcoming, member, inactiveDraft));
        stubNoRequests();

        List<CourseCatalogItemResponse> items = service.getCatalog(10L, PageRequest.of(0, 10)).getContent();

        assertThat(items).extracting(CourseCatalogItemResponse::getId).containsExactly(3L);
        assertThat(items.getFirst().getCta().getAction()).isEqualTo(CourseCtaAction.NOT_AVAILABLE);
        assertThat(items.getFirst().getCta().getLabel()).isEqualTo("Chưa mở đăng ký");
    }

    @Test
    void featuredCoursesComeFirstOrderedByFeaturedOrderAndCefrIsOnlyAHint() {
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);
        Course plain = course(1L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10);
        Course featuredLate = course(2L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10);
        featuredLate.setIsFeatured(true);
        featuredLate.setFeaturedOrder((short) 5);
        Course featuredFirst = course(3L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10);
        featuredFirst.setIsFeatured(true);
        featuredFirst.setFeaturedOrder((short) 1);
        featuredFirst.setCefrTarget(CefrLevel.C2); // far from B1: still listed, cefrMatch=false, CTA unaffected
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(plain, featuredLate, featuredFirst));
        stubNoRequests();

        List<CourseCatalogItemResponse> items = service.getCatalog(10L, PageRequest.of(0, 10)).getContent();

        assertThat(items).extracting(CourseCatalogItemResponse::getId).containsExactly(3L, 2L, 1L);
        assertThat(items.getFirst().isCefrMatch()).isFalse();
        assertThat(items.getFirst().getCta().getAction()).isEqualTo(CourseCtaAction.REQUEST_ENROLLMENT);
    }

    @Test
    void shortDescriptionFallsBackToTrimmedDescription() {
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);
        Course withTeaser = course(1L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10);
        withTeaser.setShortDescription("Teaser");
        Course longDescription = course(2L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10);
        longDescription.setDescription("word ".repeat(100));
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(withTeaser, longDescription));
        stubNoRequests();

        List<CourseCatalogItemResponse> items = service.getCatalog(10L, PageRequest.of(0, 10)).getContent();

        assertThat(items.get(0).getShortDescription()).isEqualTo("Teaser");
        assertThat(items.get(1).getShortDescription()).hasSizeLessThanOrEqualTo(200).endsWith("…");
    }

    @Test
    void paginatesInMemoryAfterSorting() {
        when(planAccessService.currentPlan(10L)).thenReturn(PlanName.PREMIUM);
        when(courseRepository.findEligibleForEnrollmentWithTeacher()).thenReturn(List.of(
                course(1L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10),
                course(2L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10),
                course(3L, PlanName.PREMIUM, CourseStatus.ENROLLING, 10)));
        stubNoRequests();

        PageResponse<CourseCatalogItemResponse> page = service.getCatalog(10L, PageRequest.of(1, 2));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent()).extracting(CourseCatalogItemResponse::getId).containsExactly(3L);
        assertThat(service.getCatalog(10L, PageRequest.of(5, 2)).getContent()).isEmpty();
    }

    @Test
    void inactiveStudentAccountIsRejected() {
        student.setIsActive(false);

        assertThatThrownBy(() -> service.getCatalog(10L, PageRequest.of(0, 10)))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }

    private void stubNoRequests() {
        when(courseStudentRepository.countActiveByCourseIds(anyCollection())).thenReturn(List.of());
        when(enrollmentRequestRepository.findByStudentIdAndCourseIdInOrderByIdDesc(any(), anyCollection()))
                .thenReturn(List.of());
    }

    private EnrollmentRequest request(Long id, Course course, EnrollmentRequestStatus status) {
        return EnrollmentRequest.builder().id(id).course(course).student(student).status(status).build();
    }

    private Course course(Long id, PlanName plan, CourseStatus status, int max) {
        return Course.builder().id(id).name("Course " + id).teacher(teacher).cefrTarget(CefrLevel.B1)
                .requiredPlan(plan).status(status).maxStudents((short) max).isActive(true)
                .startDate(today.plusDays(7)).endDate(today.plusDays(70)).build();
    }
}
