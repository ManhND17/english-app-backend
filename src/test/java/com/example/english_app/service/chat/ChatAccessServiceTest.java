package com.example.english_app.service.chat;

import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.dto.chat.ChatAccessResponse;
import com.example.english_app.repository.chat.ChatConversationMemberRepository;
import com.example.english_app.repository.subscription.UserSubscriptionRepository;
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
    private ChatConversationMemberRepository memberRepository;

    @Mock
    private UserSubscriptionRepository userSubscriptionRepository;

    @InjectMocks
    private ChatAccessService chatAccessService;

    private User student;
    private User teacher;
    private User admin;

    @BeforeEach
    void setUp() {
        student = User.builder().id(100L).email("student@test.com").role(Role.STUDENT).build();
        teacher = User.builder().id(200L).email("teacher@test.com").role(Role.TEACHER).build();
        admin = User.builder().id(300L).email("admin@test.com").role(Role.ADMIN).build();
    }

    @Test
    @DisplayName("canChat: trả về false khi id là null")
    void canChat_NullIds_ReturnsFalse() {
        assertThat(chatAccessService.canChat(null, 200L)).isFalse();
        assertThat(chatAccessService.canChat(100L, null)).isFalse();
        verifyNoInteractions(userRepository, planAccessService);
    }

    @Test
    @DisplayName("canChat: trả về false khi chat với chính mình")
    void canChat_SameUser_ReturnsFalse() {
        assertThat(chatAccessService.canChat(100L, 100L)).isFalse();
        verifyNoInteractions(userRepository, planAccessService);
    }

    @Test
    @DisplayName("canChat: trả về false khi không tìm thấy user")
    void canChat_UserNotFound_ReturnsFalse() {
        when(userRepository.findById(100L)).thenReturn(Optional.empty());
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));

        assertThat(chatAccessService.canChat(100L, 200L)).isFalse();
    }

    @Test
    @DisplayName("canChat: trả về false khi sai cặp role (cả 2 là student)")
    void canChat_InvalidRoles_ReturnsFalse() {
        User otherStudent = User.builder().id(200L).role(Role.STUDENT).build();
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(otherStudent));

        assertThat(chatAccessService.canChat(100L, 200L)).isFalse();
    }

    @Test
    @DisplayName("canChat teacher-student: false khi học viên chưa có gói PRO_MAX")
    void canChat_TeacherStudentWithoutProMax_ReturnsFalse() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PREMIUM);

        assertThat(chatAccessService.canChat(100L, 200L)).isFalse();
    }

    @Test
    @DisplayName("canChat teacher-student: true khi học viên có PRO_MAX (không cần khóa học Pro Max)")
    void canChat_TeacherStudentWithProMax_ReturnsTrue() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PRO_MAX);

        assertThat(chatAccessService.canChat(100L, 200L)).isTrue();
        // Chiều ngược lại (teacher trước, student sau) cũng cho phép.
        assertThat(chatAccessService.canChat(200L, 100L)).isTrue();
    }

    @Test
    @DisplayName("canChat admin-teacher: luôn true, không cần gói")
    void canChat_AdminTeacher_ReturnsTrue() {
        when(userRepository.findById(300L)).thenReturn(Optional.of(admin));
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));

        assertThat(chatAccessService.canChat(300L, 200L)).isTrue();
        verify(planAccessService, never()).currentPlan(anyLong());
    }

    @Test
    @DisplayName("canChat admin-student: true khi học viên có PRO_MAX")
    void canChat_AdminStudentWithProMax_ReturnsTrue() {
        when(userRepository.findById(300L)).thenReturn(Optional.of(admin));
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PRO_MAX);

        assertThat(chatAccessService.canChat(300L, 100L)).isTrue();
    }

    @Test
    @DisplayName("canChat admin-student: false khi học viên chưa có PRO_MAX")
    void canChat_AdminStudentWithoutProMax_ReturnsFalse() {
        when(userRepository.findById(300L)).thenReturn(Optional.of(admin));
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.BASIC);

        assertThat(chatAccessService.canChat(300L, 100L)).isFalse();
    }

    @Test
    @DisplayName("canChat admin-admin: false")
    void canChat_AdminAdmin_ReturnsFalse() {
        User otherAdmin = User.builder().id(400L).role(Role.ADMIN).build();
        when(userRepository.findById(300L)).thenReturn(Optional.of(admin));
        when(userRepository.findById(400L)).thenReturn(Optional.of(otherAdmin));

        assertThat(chatAccessService.canChat(300L, 400L)).isFalse();
    }

    @Test
    @DisplayName("cannotChatReason: phân biệt PLAN_REQUIRED, NOT_ALLOWED và null")
    void cannotChatReason_DistinguishesReasons() {
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(teacher));

        // Thiếu gói -> PLAN_REQUIRED
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.BASIC);
        assertThat(chatAccessService.cannotChatReason(100L, 200L)).isEqualTo("PLAN_REQUIRED");

        // Có gói -> được phép -> null
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PRO_MAX);
        assertThat(chatAccessService.cannotChatReason(100L, 200L)).isNull();
    }

    @Test
    @DisplayName("cannotChatReason: cặp role không hợp lệ -> NOT_ALLOWED")
    void cannotChatReason_InvalidPair_ReturnsNotAllowed() {
        User otherStudent = User.builder().id(200L).role(Role.STUDENT).build();
        when(userRepository.findById(100L)).thenReturn(Optional.of(student));
        when(userRepository.findById(200L)).thenReturn(Optional.of(otherStudent));

        assertThat(chatAccessService.cannotChatReason(100L, 200L)).isEqualTo("NOT_ALLOWED");
    }

    @Test
    @DisplayName("isParticipant: dựa trên bảng thành viên hội thoại")
    void isParticipant_UsesMembership() {
        ChatConversation conversation = ChatConversation.builder().id(1L).build();
        when(memberRepository.existsByConversationIdAndUserId(1L, 100L)).thenReturn(true);
        when(memberRepository.existsByConversationIdAndUserId(1L, 999L)).thenReturn(false);

        assertThat(chatAccessService.isParticipant(conversation, 100L)).isTrue();
        assertThat(chatAccessService.isParticipant(conversation, 999L)).isFalse();
        assertThat(chatAccessService.isParticipant(null, 100L)).isFalse();
    }

    @Test
    @DisplayName("canSendInGroup: GV/Admin luôn được; HV cần Pro Max")
    void canSendInGroup_StudentNeedsProMax() {
        assertThat(chatAccessService.canSendInGroup(teacher)).isTrue();
        assertThat(chatAccessService.canSendInGroup(admin)).isTrue();

        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PRO_MAX);
        assertThat(chatAccessService.canSendInGroup(student)).isTrue();

        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PREMIUM);
        assertThat(chatAccessService.canSendInGroup(student)).isFalse();
    }

    @Test
    @DisplayName("accessOf: HV có Pro Max đầy đủ, hết hạn chỉ xem, chưa từng có thì không có chat")
    void accessOf_StudentByPlanHistory() {
        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.PRO_MAX);
        ChatAccessResponse active = chatAccessService.accessOf(student);
        assertThat(active.isCanAccess()).isTrue();
        assertThat(active.isCanSend()).isTrue();

        when(planAccessService.currentPlan(100L)).thenReturn(PlanName.BASIC);
        when(userSubscriptionRepository.existsTakenWithPlans(eq(100L), anyCollection())).thenReturn(true);
        ChatAccessResponse expired = chatAccessService.accessOf(student);
        assertThat(expired.isCanAccess()).isTrue();
        assertThat(expired.isCanSend()).isFalse();
        assertThat(expired.getReason()).isEqualTo("PLAN_REQUIRED");

        when(userSubscriptionRepository.existsTakenWithPlans(eq(100L), anyCollection())).thenReturn(false);
        ChatAccessResponse never = chatAccessService.accessOf(student);
        assertThat(never.isCanAccess()).isFalse();
        assertThat(never.isCanSend()).isFalse();
    }

    @Test
    @DisplayName("accessOf: giáo viên và quản trị viên luôn đầy đủ")
    void accessOf_StaffAlwaysFull() {
        assertThat(chatAccessService.accessOf(teacher).isCanSend()).isTrue();
        assertThat(chatAccessService.accessOf(admin).isCanSend()).isTrue();
        verifyNoInteractions(planAccessService, userSubscriptionRepository);
    }

    @Test
    @DisplayName("canCreateGroup: chỉ giáo viên và quản trị viên")
    void canCreateGroup_OnlyTeacherAndAdmin() {
        assertThat(chatAccessService.canCreateGroup(teacher)).isTrue();
        assertThat(chatAccessService.canCreateGroup(admin)).isTrue();
        assertThat(chatAccessService.canCreateGroup(student)).isFalse();
        assertThat(chatAccessService.canCreateGroup(null)).isFalse();
    }
}
