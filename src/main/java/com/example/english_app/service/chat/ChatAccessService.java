package com.example.english_app.service.chat;

import com.example.english_app.entity.chat.ChatConversation;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.chat.ChatConversationMemberRepository;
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

    public static final String REASON_PLAN_REQUIRED = "PLAN_REQUIRED";
    public static final String REASON_NOT_ALLOWED = "NOT_ALLOWED";

    private final UserRepository userRepository;
    private final PlanAccessService planAccessService;
    private final ChatConversationMemberRepository memberRepository;

    /**
     * Whether two users may chat. Allowed pairings:
     * <ul>
     *     <li>ADMIN &harr; TEACHER: always.</li>
     *     <li>ADMIN &harr; STUDENT: the student must currently hold a Pro Max plan.</li>
     *     <li>TEACHER &harr; STUDENT: the student must currently hold a Pro Max plan
     *         (no longer requires a shared Pro Max class).</li>
     * </ul>
     * The two arguments are interchangeable; order does not matter.
     */
    @Transactional(readOnly = true)
    public boolean canChat(Long firstUserId, Long secondUserId) {
        if (firstUserId == null || secondUserId == null || firstUserId.equals(secondUserId)) {
            return false;
        }

        Optional<User> firstOpt = userRepository.findById(firstUserId);
        Optional<User> secondOpt = userRepository.findById(secondUserId);
        if (firstOpt.isEmpty() || secondOpt.isEmpty()) {
            return false;
        }

        return canChatBetween(firstOpt.get(), secondOpt.get());
    }

    private boolean canChatBetween(User first, User second) {
        Role firstRole = first.getRole();
        Role secondRole = second.getRole();

        // Admin <-> Teacher: always allowed.
        if (isPair(firstRole, secondRole, Role.ADMIN, Role.TEACHER)) {
            return true;
        }

        // Admin <-> Student or Teacher <-> Student: the student must hold Pro Max.
        if (isPair(firstRole, secondRole, Role.ADMIN, Role.STUDENT)
                || isPair(firstRole, secondRole, Role.TEACHER, Role.STUDENT)) {
            Long studentId = firstRole == Role.STUDENT ? first.getId() : second.getId();
            return studentHasProMax(studentId);
        }

        return false;
    }

    /**
     * Reason a pairing cannot chat: {@link #REASON_PLAN_REQUIRED} when it is a valid student pairing
     * blocked only by the missing Pro Max plan, otherwise {@link #REASON_NOT_ALLOWED}. Null when chat is allowed.
     */
    @Transactional(readOnly = true)
    public String cannotChatReason(Long firstUserId, Long secondUserId) {
        if (canChat(firstUserId, secondUserId)) {
            return null;
        }

        if (firstUserId == null || secondUserId == null || firstUserId.equals(secondUserId)) {
            return REASON_NOT_ALLOWED;
        }

        Optional<User> firstOpt = userRepository.findById(firstUserId);
        Optional<User> secondOpt = userRepository.findById(secondUserId);
        if (firstOpt.isEmpty() || secondOpt.isEmpty()) {
            return REASON_NOT_ALLOWED;
        }

        Role firstRole = firstOpt.get().getRole();
        Role secondRole = secondOpt.get().getRole();

        boolean studentPairing = isPair(firstRole, secondRole, Role.ADMIN, Role.STUDENT)
                || isPair(firstRole, secondRole, Role.TEACHER, Role.STUDENT);
        if (studentPairing) {
            Long studentId = firstRole == Role.STUDENT ? firstOpt.get().getId() : secondOpt.get().getId();
            if (!studentHasProMax(studentId)) {
                return REASON_PLAN_REQUIRED;
            }
        }

        return REASON_NOT_ALLOWED;
    }

    private boolean studentHasProMax(Long studentId) {
        PlanName plan = planAccessService.currentPlan(studentId);
        return plan != null && plan.covers(PlanName.PRO_MAX);
    }

    /** True when roles {@code a} and {@code b} are the pair {@code x}/{@code y}, in either order. */
    private boolean isPair(Role a, Role b, Role x, Role y) {
        return (a == x && b == y) || (a == y && b == x);
    }

    public boolean isParticipant(ChatConversation conversation, Long userId) {
        if (conversation == null || conversation.getId() == null || userId == null) {
            return false;
        }
        return memberRepository.existsByConversationIdAndUserId(conversation.getId(), userId);
    }

    /** Only teachers and admins may create group chats. */
    public boolean canCreateGroup(User user) {
        return user != null && (user.getRole() == Role.TEACHER || user.getRole() == Role.ADMIN);
    }
}
