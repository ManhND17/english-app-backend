package com.example.english_app.security.filter;

import com.example.english_app.exception.ApiErrorWriter;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Prevents already-issued access tokens from being used after an account is disabled. */
@Component
@RequiredArgsConstructor
public class ActiveAccountFilter extends OncePerRequestFilter {

    private final UserRepository userRepository;
    private final ApiErrorWriter apiErrorWriter;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return (HttpMethod.POST.matches(request.getMethod())
                    && "/api/v1/users/me/deletion-request".equals(path))
                || (HttpMethod.DELETE.matches(request.getMethod())
                    && "/api/v1/users/me".equals(path));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
                || !authentication.isAuthenticated()) {
            filterChain.doFilter(request, response);
            return;
        }

        Number userIdClaim = jwtAuthentication.getToken().getClaim("userId");
        if (userIdClaim != null
                && userRepository.existsByIdAndIsActiveTrue(userIdClaim.longValue())) {
            filterChain.doFilter(request, response);
            return;
        }

        SecurityContextHolder.clearContext();
        apiErrorWriter.write(request, response, ErrorCode.ACCOUNT_LOCKED);
    }
}
