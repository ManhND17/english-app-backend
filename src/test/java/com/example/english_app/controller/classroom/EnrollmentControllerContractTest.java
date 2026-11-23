package com.example.english_app.controller.classroom;

import com.example.english_app.dto.request.classroom.RejectEnrollmentRequest;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.classroom.AdminCourseSuggestionsResponse;
import com.example.english_app.dto.response.classroom.AvailableCourseResponse;
import com.example.english_app.dto.response.classroom.EnrollmentRequestResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseStatus;
import com.example.english_app.entity.enums.EnrollmentRequestStatus;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.exception.GlobalExceptionHandler;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.dto.response.classroom.CourseCatalogItemResponse;
import com.example.english_app.entity.enums.CourseCtaAction;
import com.example.english_app.service.classroom.CourseCatalogService;
import com.example.english_app.service.classroom.CourseService;
import com.example.english_app.service.classroom.CourseStudentService;
import com.example.english_app.service.classroom.EnrollmentCommandService;
import com.example.english_app.service.classroom.EnrollmentQueryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EnrollmentControllerContractTest {

    private final CourseService courseService = mock(CourseService.class);
    private final CourseStudentService courseStudentService = mock(CourseStudentService.class);
    private final EnrollmentQueryService queryService = mock(EnrollmentQueryService.class);
    private final EnrollmentCommandService commandService = mock(EnrollmentCommandService.class);
    private final CourseCatalogService catalogService = mock(CourseCatalogService.class);
    private final UserRepository userRepository = mock(UserRepository.class);

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                        new StudentCourseController(courseStudentService, queryService, commandService, catalogService, userRepository),
                        new StudentEnrollmentController(queryService, commandService, userRepository),
                        new AdminCourseController(courseService, queryService),
                        new AdminEnrollmentController(queryService, commandService, userRepository))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void studentAndAdminEnrollmentControllersDeclareStrictRolePreAuthorize() {
        assertThat(StudentCourseController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('STUDENT')");
        assertThat(StudentEnrollmentController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('STUDENT')");
        assertThat(AdminCourseController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");
        assertThat(AdminEnrollmentController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void studentCatalogReturnsPromotionCardWithBackendDecidedCtaAndNoTeacherEmail() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("student@example.com", "pw"));
        when(userRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(User.builder().id(10L).email("student@example.com").build()));
        CourseCatalogItemResponse item = CourseCatalogItemResponse.builder()
                .id(15L).name("IELTS Speaking").shortDescription("Luyện nói").requiredPlan(PlanName.PRO_MAX)
                .featured(true).planEligible(false).cefrMatch(true).requestStatus("NONE").seatsLeft(3L)
                .teacher(CourseCatalogItemResponse.Teacher.builder().id(7L).fullName("A").build())
                .cta(CourseCatalogItemResponse.Cta.builder()
                        .action(CourseCtaAction.UPGRADE_PLAN).label("Nâng cấp gói Pro Max để đăng ký").build())
                .build();
        when(catalogService.getCatalog(eq(10L), any())).thenReturn(PageResponse.<CourseCatalogItemResponse>builder()
                .currentPage(0).pageSize(10).totalPages(1).totalElements(1).content(List.of(item)).build());

        mvc.perform(get("/api/v1/student/courses/catalog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(15))
                .andExpect(jsonPath("$.data.content[0].requiredPlan").value("PRO_MAX"))
                .andExpect(jsonPath("$.data.content[0].planEligible").value(false))
                .andExpect(jsonPath("$.data.content[0].cta.action").value("UPGRADE_PLAN"))
                .andExpect(jsonPath("$.data.content[0].teacher.fullName").value("A"))
                .andExpect(jsonPath("$.data.content[0].teacher.email").doesNotExist());
    }

    @Test
    void studentCatalogPageSizeIsCappedAtTwenty() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("student@example.com", "pw"));
        when(userRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(User.builder().id(10L).email("student@example.com").build()));
        when(catalogService.getCatalog(eq(10L), any())).thenReturn(PageResponse.<CourseCatalogItemResponse>builder()
                .content(List.of()).build());

        mvc.perform(get("/api/v1/student/courses/catalog").param("size", "500")).andExpect(status().isOk());

        verify(catalogService).getCatalog(eq(10L), eq(PageRequest.of(0, 20)));
    }

    @Test
    void studentAvailableCoursesAndEnrollmentRequestEndpoints() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("student@example.com", "pw"));
        when(userRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(User.builder().id(10L).email("student@example.com").build()));

        when(queryService.getAvailableCoursesForStudent(10L)).thenReturn(List.of(
                AvailableCourseResponse.builder()
                        .id(20L).name("IELTS B1").cefrTarget(CefrLevel.B1).requiredPlan(PlanName.PREMIUM)
                        .status(CourseStatus.ENROLLING).maxStudents(30).activeStudents(10L).seatsLeft(20L)
                        .canRequest(true).requestStatus("NONE").build()));

        mvc.perform(get("/api/v1/student/courses/available"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value(20))
                .andExpect(jsonPath("$.data[0].seatsLeft").value(20));

        when(commandService.createRequest(eq(10L), eq(20L), any()))
                .thenReturn(EnrollmentRequestResponse.builder()
                        .id(501L).courseId(20L).studentId(10L).status(EnrollmentRequestStatus.PENDING).build());

        mvc.perform(post("/api/v1/student/courses/20/enrollment-requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Xin vào khóa học\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(501))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        when(commandService.cancelRequest(10L, 501L))
                .thenReturn(EnrollmentRequestResponse.builder()
                        .id(501L).status(EnrollmentRequestStatus.CANCELLED).build());

        mvc.perform(delete("/api/v1/student/enrollment-requests/501"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
    }

    @Test
    void adminSuggestionsQueueApproveAndRejectValidateInput() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin@example.com", "pw"));
        when(userRepository.findByEmail("admin@example.com"))
                .thenReturn(Optional.of(User.builder().id(1L).email("admin@example.com").build()));

        when(queryService.getCourseSuggestionsForAdmin(10L)).thenReturn(
                AdminCourseSuggestionsResponse.builder()
                        .student(AdminCourseSuggestionsResponse.StudentSummary.builder()
                                .id(10L).fullName("Lan").currentPlan(PlanName.PREMIUM).cefrLevel(CefrLevel.B1).isActive(true).build())
                        .courses(List.of())
                        .build());

        mvc.perform(get("/api/v1/admin/courses/suggestions").param("studentId", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.student.id").value(10))
                .andExpect(jsonPath("$.data.courses").isArray());

        PageResponse<EnrollmentRequestResponse> page = PageResponse.of(
                new PageImpl<>(List.of(EnrollmentRequestResponse.builder()
                        .id(601L).status(EnrollmentRequestStatus.PENDING).build()), PageRequest.of(0, 10), 1),
                List.of(EnrollmentRequestResponse.builder().id(601L).status(EnrollmentRequestStatus.PENDING).build()));
        when(queryService.listRequestsForAdmin(eq(EnrollmentRequestStatus.PENDING), eq(20L), any())).thenReturn(page);

        mvc.perform(get("/api/v1/admin/enrollment-requests")
                        .param("status", "PENDING")
                        .param("courseId", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(601));

        when(commandService.approveRequest(601L, 1L))
                .thenReturn(EnrollmentRequestResponse.builder().id(601L).status(EnrollmentRequestStatus.APPROVED).build());

        mvc.perform(post("/api/v1/admin/enrollment-requests/601/approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mvc.perform(post("/api/v1/admin/enrollment-requests/601/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.VALIDATION_FAILED.getCode()));
        verify(commandService, org.mockito.Mockito.never()).rejectRequest(any(), any(), any());

        when(commandService.rejectRequest(eq(601L), eq(1L), any(RejectEnrollmentRequest.class)))
                .thenReturn(EnrollmentRequestResponse.builder()
                        .id(601L).status(EnrollmentRequestStatus.REJECTED).decisionNote("Đầy chỗ").build());

        mvc.perform(post("/api/v1/admin/enrollment-requests/601/reject")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Đầy chỗ\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));
        verify(commandService).rejectRequest(eq(601L), eq(1L), any(RejectEnrollmentRequest.class));
    }
}
