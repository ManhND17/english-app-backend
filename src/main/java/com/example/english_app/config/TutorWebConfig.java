package com.example.english_app.config;

import com.example.english_app.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * tutor.enabled=false turns every tutor endpoint but GET /tutor/config into 503 TUTOR_DISABLED, without touching the
 * rest of the API.
 */
@Configuration
@RequiredArgsConstructor
public class TutorWebConfig implements WebMvcConfigurer {

    public static final String CONFIG_PATH = "/api/v1/tutor/config";

    private final TutorProperties properties;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                if (!properties.isEnabled()) {
                    throw ErrorCode.TUTOR_DISABLED.toException();
                }
                return true;
            }
        }).addPathPatterns("/api/v1/tutor/**", "/api/v1/admin/tutor/**")
                // The app reads enabled=false from here to hide the tutor instead of meeting 503 later.
                .excludePathPatterns(CONFIG_PATH);
    }
}
