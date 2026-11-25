package com.example.english_app.service.tutor;

import com.example.english_app.entity.user.User;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TutorAccess {

    private final UserRepository users;

    public TutorUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw ErrorCode.UNAUTHORIZED.toException();
        }
        User user = users.findByEmail(auth.getName()).orElseThrow(ErrorCode.USER_NOT_FOUND::toException);
        return new TutorUser(user.getId(), user.getRole());
    }
}
