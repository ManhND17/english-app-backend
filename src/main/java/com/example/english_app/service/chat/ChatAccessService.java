package com.example.english_app.service.chat;

import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.classroom.CourseStudentRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.PlanAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatAccessService {

    private final UserRepository userRepository;
    private final PlanAccessService planAccessService;
    private final CourseStudentRepository courseStudentRepository;

    @Transactional(readOnly = true)
    public boolean canChat(Long studentId, Long teacherId) {
        if (studentId == null || teacherId == null) {
            return false;
        }

        // 1. Roles check
        Optional<User> studentOpt = userRepository.findById(studentId);
        Optional<User> teacherOpt = userRepository.findById(teacherId);
        if (studentOpt.isEmpty() || teacherOpt.isEmpty()) {
            return false;
        }
        User student = studentOpt.get();
        User teacher = teacherOpt.get();
        if (student.getRole() != Role.STUDENT || teacher.getRole() != Role.TEACHER) {
            return false;
        }

        // 2. Pro Max subscription check for student
        PlanName studentPlan = planAccessService.currentPlan(studentId);
        if (studentPlan == null || !studentPlan.covers(PlanName.PRO_MAX)) {
            return false;
        }

        // 3. Active enrollment in an active, non-ended PRO_MAX course taught by this teacher
        return courseStudentRepository.hasActiveProMaxEnrollmentWithTeacher(studentId, teacherId, PlanName.PRO_MAX);
    }

    @Transactional(readOnly = true)
    public String cannotChatReason(Long studentId, Long teacherId) {
        if (canChat(studentId, teacherId)) {
            return null;
        }

        // Check if plan is the reason
        PlanName studentPlan = planAccessService.currentPlan(studentId);
        if (studentPlan == null || !studentPlan.covers(PlanName.PRO_MAX)) {
            return "PLAN_REQUIRED";
        }

        return "NOT_ALLOWED";
    }

    public boolean isParticipant(ChatConversation conversation, Long userId) {
        if (conversation == null || userId == null) {
            return false;
        }
        return conversation.getStudent().getId().equals(userId)
                || conversation.getTeacher().getId().equals(userId);
    }

    public Long getCounterpartId(ChatConversation conversation, Long currentUserId) {
        if (conversation.getStudent().getId().equals(currentUserId)) {
            return conversation.getTeacher().getId();
        }
        return conversation.getStudent().getId();
    }
}

