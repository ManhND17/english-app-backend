package com.example.english_app.service.practice;

import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
@RequiredArgsConstructor
public class SkillExerciseEditorAccess {

    private final UserRepository userRepository;

    public User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        return userRepository.findByEmail(EmailUtils.normalize(authentication.getName()))
                .filter(user -> user.getDeletedAt() == null)
                .orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
    }

    public User requireCanModify(SkillExercise exercise) {
        return requireCanModify(exercise, currentUser());
    }

    public User requireCanModify(SkillExercise exercise, User actor) {
        if (actor == null) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        if (actor.getRole() == Role.ADMIN) {
            return actor;
        }
        boolean ownDraft = actor.getRole() == Role.TEACHER
                && exercise.getStatus() == ExerciseStatus.DRAFT
                && exercise.getCreatedBy() != null
                && Objects.equals(exercise.getCreatedBy().getId(), actor.getId());
        if (!ownDraft) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }
        return actor;
    }
}
