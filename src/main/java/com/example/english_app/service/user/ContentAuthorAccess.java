package com.example.english_app.service.user;

import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Ownership rule for shared content (vocabulary, speaking scenarios): admins change anything, a teacher only what
 * they created. Content with no recorded author counts as admin-owned.
 */
@Component
@RequiredArgsConstructor
public class ContentAuthorAccess {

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

    public static boolean isAdmin(User actor) {
        return actor.getRole() == Role.ADMIN;
    }

    public void requireAdminOrAuthor(User actor, Long authorId) {
        if (isAdmin(actor)) {
            return;
        }
        if (actor.getRole() != Role.TEACHER || !Objects.equals(authorId, actor.getId())) {
            throw ErrorCode.ACCESS_DENIED.toException();
        }
    }
}
