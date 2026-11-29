package com.example.english_app.service.speaking;

import com.example.english_app.controller.speaking.SpeakingScenarioController;
import com.example.english_app.entity.enums.ModuleType;
import com.example.english_app.entity.speaking.SpeakingScenario;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.SpeakingMapper;
import com.example.english_app.repository.course.AssignmentRepository;
import com.example.english_app.repository.speaking.SpeakingScenarioRepository;
import com.example.english_app.repository.speaking.SpeakingSessionRepository;
import com.example.english_app.repository.speaking.SpeakingStartRequestRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.service.user.ContentAuthorAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SpeakingScenarioServiceTest {

    @Mock private SpeakingScenarioRepository speakingScenarioRepository;
    @Mock private SpeakingSessionRepository speakingSessionRepository;
    @Mock private SpeakingStartRequestRepository speakingStartRequestRepository;
    @Mock private AssignmentRepository assignmentRepository;
    @Mock private TopicRepository topicRepository;
    @Mock private SpeakingMapper speakingMapper;
    @Mock private SpeakingJson json;
    @Mock private ContentAuthorAccess authorAccess;
    @Mock private UserRepository userRepository;
    @InjectMocks private SpeakingScenarioService service;

    private final SpeakingScenario scenario = SpeakingScenario.builder().id(5).isActive(true).build();

    @BeforeEach
    void systemScenario() {
        lenient().when(speakingScenarioRepository.findByIdAndOwnerIdIsNull(5)).thenReturn(Optional.of(scenario));
        lenient().when(speakingSessionRepository.existsByScenarioId(5)).thenReturn(false);
        lenient().when(speakingStartRequestRepository.existsByScenarioId(5)).thenReturn(false);
        lenient().when(assignmentRepository.existsByModuleTypeAndRefId(ModuleType.SPEAKING, 5L)).thenReturn(false);
    }

    @Test
    void unusedScenarioIsDeleted() {
        service.delete(5);

        verify(speakingScenarioRepository).delete(scenario);
    }

    @Test
    void scenarioWithSessionsCannotBeDeleted() {
        when(speakingSessionRepository.existsByScenarioId(5)).thenReturn(true);

        assertInUse();
    }

    @Test
    void scenarioAssignedToACourseCannotBeDeleted() {
        when(assignmentRepository.existsByModuleTypeAndRefId(ModuleType.SPEAKING, 5L)).thenReturn(true);

        assertInUse();
    }

    @Test
    void adminsAndTeachersMayCallDelete() throws NoSuchMethodException {
        PreAuthorize rule = SpeakingScenarioController.class.getMethod("deleteScenario", Integer.class)
                .getAnnotation(PreAuthorize.class);

        assertThat(rule.value()).isEqualTo("hasRole('ADMIN') or hasRole('TEACHER')");
    }

    private void assertInUse() {
        assertThatThrownBy(() -> service.delete(5))
                .isInstanceOf(AppException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SCENARIO_IN_USE);
        verify(speakingScenarioRepository, never()).delete(any());
    }
}
