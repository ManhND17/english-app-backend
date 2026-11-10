package com.example.english_app.service.chat;

import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatAccessServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PlanAccessService planAccessService;

    @Mock
    private CourseStudentRepository courseStudentRepository;

    @InjectMocks
    private ChatAccessService chatAccessService;

    private User student;
    private User teacher;

    @BeforeEach
    void setUp() {
        student = User.builder()
                .id(100L)
                .email("student@test.com")
                .role(Role.STUDENT)
                .build();

        teacher = User.builder()
                .id(200L)
                .email("teacher@test.com")
                .role(Role.TEACHER)
                .build();
    }

    @Test
    @DisplayName("canChat: trả về false khi id là null")
    void canChat_NullIds_ReturnsFalse() {
        assertThat(chatAccessService.canChat(null, 200L)).isFalse();
        assertThat(chatAccessService.canChat(100L, null)).isFalse();
        verifyNoInteractions(userRepository, planAccessService, courseStudentRepository);
    }

    @Test
    @DisplayName("canChat: trả về false khi không tìm thấy user")
    void canChat_UserNotFound_ReturnsFalse() {
        when(userRepository.findById(100L)).thenReturn(Optional.empty());
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));

        assertThat(chatAccessService.canChat(100L, 200L)).isFalse();
    }

    @Test
    @DisplayName("canChat: trả về false khi sai role (ví dụ cả 2 là student)")
    void canChat_InvalidRoles_ReturnsFalse() {
        User otherStudent = User.builder().id(200L).role(Role.STUDENT).build();
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(otherStudent));

        assertThat(chatAccessService.canChat(100L, 200L)).isFalse();
    }

    @Test
    @DisplayName("canChat: trả về false khi học viên chưa có gói PRO_MAX")
    void canChat_StudentWithoutProMax_ReturnsFalse() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PREMIUM);

        assertThat(chatAccessService.canChat(100L, 200L)).isFalse();
        verify(courseStudentRepository, never()).hasActiveProMaxEnrollmentWithTeacher(anyLong(), anyLong(), any());
    }

    @Test
    @DisplayName("canChat: trả về false khi học viên có PRO_MAX nhưng không có lớp Pro Max đang học với giáo viên này")
    void canChat_StudentWithProMax_NoEnrollment_ReturnsFalse() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PRO_MAX);
        when(courseStudentRepository.hasActiveProMaxEnrollmentWithTeacher(100L, 200L, PlanName.PRO_MAX)).thenReturn(false);

        assertThat(chatAccessService.canChat(100L, 200L)).isFalse();
    }

    @Test
    @DisplayName("canChat: trả về true khi thỏa mãn cả 3 điều kiện (role, Pro Max plan, và active Pro Max course)")
    void canChat_AllConditionsMet_ReturnsTrue() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PRO_MAX);
        when(courseStudentRepository.hasActiveProMaxEnrollmentWithTeacher(100L, 200L, PlanName.PRO_MAX)).thenReturn(true);

        assertThat(chatAccessService.canChat(100L, 200L)).isTrue();
    }

    @Test
    @DisplayName("cannotChatReason: phân biệt lý do PLAN_REQUIRED và NOT_ALLOWED")
    void cannotChatReason_DistinguishesReasons() {
        // Plan missing
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.BASIC);

        assertThat(chatAccessService.cannotChatReason(100L, 200L)).isEqualTo("PLAN_REQUIRED");

        // Plan ok but enrollment missing
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PRO_MAX);
        when(courseStudentRepository.hasActiveProMaxEnrollmentWithTeacher(100L, 200L, PlanName.PRO_MAX)).thenReturn(false);

        assertThat(chatAccessService.cannotChatReason(100L, 200L)).isEqualTo("NOT_ALLOWED");

        // Allowed
        when(courseStudentRepository.hasActiveProMaxEnrollmentWithTeacher(100L, 200L, PlanName.PRO_MAX)).thenReturn(true);
        assertThat(chatAccessService.cannotChatReason(100L, 200L)).isNull();
    }

    @Test
    @DisplayName("isParticipant: chỉ chấp nhận student hoặc teacher của hội thoại")
    void isParticipant_ChecksBothParties() {
        ChatConversation conversation = ChatConversation.builder()
                .id(1L)
                .student(student)
                .teacher(teacher)
                .build();

        assertThat(chatAccessService.isParticipant(conversation, 100L)).isTrue();
        assertThat(chatAccessService.isParticipant(conversation, 200L)).isTrue();
        assertThat(chatAccessService.isParticipant(conversation, 999L)).isFalse();
        assertThat(chatAccessService.isParticipant(null, 100L)).isFalse();
    }

    @Test
    @DisplayName("getCounterpartId: trả về id của người đối diện")
    void getCounterpartId_ReturnsCounterpart() {
        ChatConversation conversation = ChatConversation.builder()
                .id(1L)
                .student(student)
                .teacher(teacher)
                .build();

        assertThat(chatAccessService.getCounterpartId(conversation, 100L)).isEqualTo(200L);
        assertThat(chatAccessService.getCounterpartId(conversation, 200L)).isEqualTo(100L);
    }
}
