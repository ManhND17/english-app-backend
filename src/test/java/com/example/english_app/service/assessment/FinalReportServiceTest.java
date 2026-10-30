package com.example.english_app.service.assessment;

import com.example.english_app.dto.response.FinalAssessmentResponse;
import com.example.english_app.entity.assessment.CourseAssessment;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.CourseAssessmentStatus;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.assessment.CourseAssessmentRepository;
import com.example.english_app.service.classroom.CourseAccessService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinalReportServiceTest {

    @Mock private CourseAssessmentRepository assessmentRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private FinalFeedbackService feedbackService;

    private FinalReportService service;

    @BeforeEach
    void setUp() {
        service = new FinalReportService(assessmentRepository, courseAccessService, new ObjectMapper(), feedbackService);
    }

    @Test
    void aPendingReportHasItsNumbersButNoFeedbackYet() {
        when(assessmentRepository.findByIdAndStudentId(5L, 7L)).thenReturn(Optional.of(report()));

        FinalAssessmentResponse response = service.myReport(7L, 5L);

        assertThat(response.status()).isEqualTo("PENDING");
        assertThat(response.cefrBefore()).isEqualTo("A2");
        assertThat(response.skills()).hasSize(1);
        assertThat(response.overview().path("weeks").asInt()).isEqualTo(8);
        assertThat(response.strengths()).containsExactly("READING");
        assertThat(response.weaknesses()).containsExactly("LISTENING");
        assertThat(response.recommendation().path("targetCefr").asText()).isEqualTo("B2");
        assertThat(response.feedback()).isNull();
    }

    @Test
    void someoneElsesReportIsNotFound() {
        when(assessmentRepository.findByIdAndStudentId(5L, 8L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.myReport(8L, 5L))
                .isInstanceOfSatisfying(AppException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FINAL_REPORT_NOT_FOUND));
    }

    @Test
    void aTeacherOutsideTheStudentsClassesIsRefused() {
        doThrow(ErrorCode.COURSE_ACCESS_DENIED.toException()).when(courseAccessService).requireStudentViewer(3L, 7L);

        assertThatThrownBy(() -> service.reportsForViewer(3L, 7L)).isInstanceOf(AppException.class);
        verify(assessmentRepository, never()).findByStudentIdOrderByCreatedAtDesc(7L);
    }

    @Test
    void aViewerGetsTheStudentsReports() {
        when(assessmentRepository.findByStudentIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(report()));

        assertThat(service.reportsForViewer(1L, 7L)).hasSize(1);
        verify(courseAccessService).requireStudentViewer(1L, 7L);
    }

    @Test
    void aReportStuckInPendingGetsItsFeedbackWhenOpened() {
        CourseAssessment stuck = report();
        stuck.setUpdatedAt(LocalDateTime.now().minusMinutes(10));
        CourseAssessment ready = report();
        ready.setStatus(CourseAssessmentStatus.READY);
        ready.setFeedback("{\"summary\":\"ok\"}");
        when(assessmentRepository.findByIdAndStudentId(5L, 7L)).thenReturn(Optional.of(stuck));
        when(feedbackService.generate(5L)).thenReturn(ready);

        FinalAssessmentResponse response = service.myReport(7L, 5L);

        assertThat(response.status()).isEqualTo("READY");
        assertThat(response.feedback().path("summary").asText()).isEqualTo("ok");
    }

    private static CourseAssessment report() {
        return CourseAssessment.builder()
                .id(5L)
                .studentId(7L)
                .roadmapVersion(2)
                .status(CourseAssessmentStatus.PENDING)
                .cefrBefore(CefrLevel.A2)
                .cefrAfter(CefrLevel.B1)
                .skills("""
                        {"items":[{"skill":"READING","inTest":true,"cefrAfter":"B1"}],
                         "overview":{"weeks":8,"studyMinutes":1240,"activeDays":41,"activities":156},
                         "strengths":["READING"],"weaknesses":["LISTENING"]}""")
                .recommendation("{\"rule\":\"LEVEL_UP\",\"targetCefr\":\"B2\"}")
                .completedAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }
}
