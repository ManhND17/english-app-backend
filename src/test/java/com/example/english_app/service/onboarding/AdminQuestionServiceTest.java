package com.example.english_app.service.onboarding;

import com.example.english_app.dto.request.AdminQuestionRequest;
import com.example.english_app.dto.response.AdminQuestionResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.QuestionBankStatsResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.question.Question;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.question.PlacementTestAnswerRepository;
import com.example.english_app.repository.question.QuestionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("Admin Placement Questions Service Tests")
class AdminQuestionServiceTest {

    @Mock private QuestionRepository questionRepository;
    @Mock private PlacementTestAnswerRepository placementTestAnswerRepository;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();
    @Spy private PlacementQuestionQualityValidator qualityValidator =
            new PlacementQuestionQualityValidator(objectMapper);
    @InjectMocks private AdminQuestionServiceImpl adminQuestionService;

    private Question buildQuestion(Long id, CefrLevel level, Skill skill) {
        return Question.builder()
                .id(id)
                .cefrLevel(level)
                .skill(skill)
                .questionType(QuestionType.MULTIPLE_CHOICE)
                .contentJson("{\"question\":\"Test\",\"options\":[\"A\",\"B\"]}")
                .correctAnswer("A")
                .timeoutSeconds(30)
                .isActive(true)
                .build();
    }

    @Test
    @DisplayName("Admin lấy danh sách câu hỏi phân trang")
    void testGetQuestions() {
        Question q = buildQuestion(1L, CefrLevel.A1, Skill.VOCABULARY);
        Pageable pageable = PageRequest.of(0, 10);
        given(questionRepository.findByFilters(eq(CefrLevel.A1), eq(Skill.VOCABULARY), eq(true), isNull(), eq(pageable)))
                .willReturn(new PageImpl<>(List.of(q), pageable, 1));

        PageResponse<AdminQuestionResponse> response = adminQuestionService.getQuestions(
                CefrLevel.A1, Skill.VOCABULARY, true, null, pageable);

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getTotalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("Admin tạo câu hỏi mới")
    void testCreateQuestion() {
        Question saved = buildQuestion(10L, CefrLevel.B1, Skill.GRAMMAR);
        given(questionRepository.save(any(Question.class))).willReturn(saved);

        AdminQuestionRequest request = AdminQuestionRequest.builder()
                .cefrLevel(CefrLevel.B1)
                .skill(Skill.GRAMMAR)
                .questionType(QuestionType.MULTIPLE_CHOICE)
                .contentJson("{\"question\":\"If I had known, I ___ earlier.\","
                        + "\"options\":[\"would call\",\"would have called\",\"called\",\"had called\"]}")
                .correctAnswer("would have called")
                .timeoutSeconds(30)
                .build();

        AdminQuestionResponse response = adminQuestionService.createQuestion(request);
        assertThat(response.getId()).isEqualTo(10L);
        assertThat(response.getSkill()).isEqualTo(Skill.GRAMMAR);
    }

    @Test
    @DisplayName("Admin toggle activate câu hỏi")
    void testToggleActivate() {
        Question q = buildQuestion(5L, CefrLevel.A2, Skill.READING);
        q.setIsActive(true);
        given(questionRepository.findById(5L)).willReturn(Optional.of(q));
        given(questionRepository.save(any(Question.class))).willReturn(q);

        adminQuestionService.toggleActive(5L, false);
        verify(questionRepository).save(any(Question.class));
        assertThat(q.getIsActive()).isFalse();
    }

    @Test
    @DisplayName("Admin xem thống kê ngân hàng câu hỏi")
    void testGetStats() {
        given(questionRepository.countByIsActiveTrue()).willReturn(40L);
        given(questionRepository.countByIsActiveFalse()).willReturn(5L);
        given(questionRepository.countActiveGroupByLevel()).willReturn(
                List.of(new Object[]{CefrLevel.A1, 10L}, new Object[]{CefrLevel.B1, 20L})
        );
        given(questionRepository.countActiveGroupBySkill()).willReturn(
                List.of(new Object[]{Skill.GRAMMAR, 15L}, new Object[]{Skill.VOCABULARY, 25L})
        );
        given(questionRepository.countGroupByLevelAndSkillAndActive()).willReturn(
                List.of(
                    new Object[]{CefrLevel.A1, Skill.GRAMMAR, true, 5L},
                    new Object[]{CefrLevel.A1, Skill.VOCABULARY, true, 5L}
                )
        );

        QuestionBankStatsResponse stats = adminQuestionService.getStats();

        assertThat(stats.getTotalActive()).isEqualTo(40L);
        assertThat(stats.getTotalInactive()).isEqualTo(5L);
        assertThat(stats.getByLevel()).containsKey(CefrLevel.A1);
        assertThat(stats.getBySkill()).containsKey(Skill.GRAMMAR);
        assertThat(stats.getBreakdown()).hasSize(2);
    }

    @Test
    @DisplayName("Admin tạo câu hỏi với schema JSON không hợp lệ sẽ ném ngoại lệ")
    void testCreateQuestion_InvalidSchema() {
        AdminQuestionRequest request = AdminQuestionRequest.builder()
                .cefrLevel(CefrLevel.B1)
                .skill(Skill.GRAMMAR)
                .questionType(QuestionType.MULTIPLE_CHOICE)
                .contentJson("{\"question\":\"Missing options field\"}")
                .correctAnswer("Answer")
                .timeoutSeconds(30)
                .build();

        assertThatThrownBy(() -> adminQuestionService.createQuestion(request))
                .isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("Listening chưa có media không được active")
    void createActiveListeningWithoutMediaIsRejected() {
        AdminQuestionRequest request = AdminQuestionRequest.builder()
                .cefrLevel(CefrLevel.A2)
                .skill(Skill.LISTENING)
                .questionType(QuestionType.LISTENING)
                .contentJson("{\"transcript\":\"It is raining\",\"question\":\"Weather?\","
                        + "\"options\":[\"rain\",\"sun\"]}")
                .correctAnswer("rain")
                .timeoutSeconds(30)
                .isActive(true)
                .build();

        assertThatThrownBy(() -> adminQuestionService.createQuestion(request))
                .isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("Pronunciation reference phải khớp từ hiển thị")
    void pronunciationReferenceMismatchIsRejected() {
        AdminQuestionRequest request = AdminQuestionRequest.builder()
                .cefrLevel(CefrLevel.A2)
                .skill(Skill.PRONUNCIATION)
                .questionType(QuestionType.PRONUNCIATION)
                .contentJson("{\"word\":\"comfortable\",\"ipaTranscription\":\"/test/\"}")
                .correctAnswer("different")
                .timeoutSeconds(30)
                .isActive(false)
                .build();

        assertThatThrownBy(() -> adminQuestionService.createQuestion(request))
                .isInstanceOf(AppException.class);
    }

    @Test
    @DisplayName("Admin xóa câu hỏi chưa có dữ liệu trả lời")
    void testDeleteQuestion() {
        Question question = buildQuestion(10L, CefrLevel.A1, Skill.VOCABULARY);
        given(questionRepository.findById(10L)).willReturn(Optional.of(question));
        given(placementTestAnswerRepository.existsByQuestionId(10L)).willReturn(false);

        adminQuestionService.deleteQuestion(10L);

        verify(questionRepository).delete(question);
        verify(questionRepository).flush();
    }

    @Test
    void deleteQuestion_notFound_throwsQuestionNotFound() {
        given(questionRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> adminQuestionService.deleteQuestion(999L))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.QUESTION_NOT_FOUND);
                    assertThat(ex.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                });

        verify(questionRepository, never()).delete(any());
    }

    @Test
    void getQuestionById_notFound_throwsQuestionNotFound() {
        given(questionRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> adminQuestionService.getQuestionById(999L))
                .isInstanceOfSatisfying(AppException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.QUESTION_NOT_FOUND));
    }

    @Test
    void deleteQuestion_referencedByPlacementTestAnswers_throwsQuestionInUseConflict() {
        Question question = buildQuestion(10L, CefrLevel.A1, Skill.VOCABULARY);
        given(questionRepository.findById(10L)).willReturn(Optional.of(question));
        given(placementTestAnswerRepository.existsByQuestionId(10L)).willReturn(true);

        assertThatThrownBy(() -> adminQuestionService.deleteQuestion(10L))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.QUESTION_IN_USE);
                    assertThat(ex.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                });

        verify(questionRepository, never()).delete(any());
    }

    @Test
    void deleteQuestion_referencedByActiveSessionOrClaim_mapsDataIntegrityViolationToQuestionInUse() {
        Question question = buildQuestion(10L, CefrLevel.A1, Skill.VOCABULARY);
        given(questionRepository.findById(10L)).willReturn(Optional.of(question));
        given(placementTestAnswerRepository.existsByQuestionId(10L)).willReturn(false);
        doThrow(new DataIntegrityViolationException("fk_current_question")).when(questionRepository).flush();

        assertThatThrownBy(() -> adminQuestionService.deleteQuestion(10L))
                .isInstanceOfSatisfying(AppException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.QUESTION_IN_USE);
                    assertThat(ex.getErrorCode().getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                });
    }

    @Test
    void errorCodesHaveUniqueNumericValues() {
        Set<Integer> distinctCodes = Arrays.stream(ErrorCode.values())
                .map(ErrorCode::getCode)
                .collect(Collectors.toSet());
        assertThat(distinctCodes).hasSize(ErrorCode.values().length);
    }
}
