package com.example.english_app.service.practice;

import com.example.english_app.entity.enums.ExerciseStatus;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Who may change a skill exercise. Admins may change any row; teachers only author drafts: they may edit,
 * delete and voice the DRAFT rows they created, and never touch published content or publish it.
 */
@Component
@RequiredArgsConstructor
public class SkillExerciseEditorAccess {

    private final UserRepository userRepository;

    public User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());
    }

    /** Returns the current user once they are allowed to change {@code exercise}. */
    public User requireCanModify(SkillExercise exercise) {
        User user = currentUser();
        if (user.getRole() == Role.ADMIN) {
            return user;
        }
        boolean ownDraft = exercise.getStatus() == ExerciseStatus.DRAFT
                && exercise.getCreatedBy() != null
                && Objects.equals(exercise.getCreatedBy().getId(), user.getId());
        if (!ownDraft) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }
        return user;
    }
}
