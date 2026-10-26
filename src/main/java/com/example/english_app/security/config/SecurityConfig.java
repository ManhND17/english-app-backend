package com.example.english_app.security.config;

import org.springframework.http.HttpMethod;

import com.example.english_app.exception.ApiErrorWriter;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.security.oauth2.CustomOAuth2UserService;
import com.example.english_app.security.oauth2.OAuth2FailureHandler;
import com.example.english_app.security.oauth2.OAuth2SuccessHandler;
import com.example.english_app.security.filter.ActiveAccountFilter;
import com.example.english_app.security.userdetails.CustomUserDetailsService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.Ordered;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

        /** Called by Google Pub/Sub with its own OIDC token, verified by GooglePlayPushVerifier. */
        private static final String GOOGLE_PLAY_NOTIFICATIONS_PATH = "/api/v1/iap/google/notifications";

        private final CustomUserDetailsService userDetailsService;
        private final CustomOAuth2UserService oAuth2UserService;
        private final OAuth2SuccessHandler oAuth2SuccessHandler;
        private final OAuth2FailureHandler oAuth2FailureHandler;
        private final ActiveAccountFilter activeAccountFilter;
        private final ApiErrorWriter apiErrorWriter;

        @Value("${app.cors.allowed-origins}")
        private List<String> allowedOrigins;

        @Bean
        @Order(2)
        public SecurityFilterChain defaultFilterChain(
                        HttpSecurity http) throws Exception {
                http
                                .csrf(csrf -> csrf.disable())
                                .cors(cors -> cors
                                                .configurationSource(corsConfigurationSource()))
                                .securityMatcher(
                                                "/api/v1/**",
                                                "/oauth2/**",
                                                "/login/**",
                                                "/swagger-ui/**",
                                                "/v3/api-docs/**",
                                                "/actuator/**",
                                                "/legal/**")
                                .authorizeHttpRequests(auth -> auth
                                                .requestMatchers(
                                                                "/swagger-ui/**",
                                                                "/v3/api-docs/**",
                                                                "/oauth2/**",
                                                                "/login/**",
                                                                "/legal/**",
                                                                "/api/v1/auth/register",
                                                                "/api/v1/auth/login",
                                                                "/api/v1/auth/forgot-password",
                                                                "/api/v1/auth/reset-password",
                                                                "/api/v1/auth/refresh-token",
                                                                "/api/v1/auth/oauth2/exchange",
                                                                "/api/v1/public/app-info",
                                                                "/api/v1/public/account-deletion/**",
                                                                "/api/v1/payments/vnpay-return",
                                                                "/api/v1/payments/vnpay-ipn",
                                                                GOOGLE_PLAY_NOTIFICATIONS_PATH,
                                                                "/actuator/health")
                                                .permitAll()
                                                .requestMatchers("/actuator/**")
                                                .hasRole("ADMIN")
                                                .requestMatchers("/api/v1/ipa/phonemes/tts/**")
                                                .authenticated()
                                                .requestMatchers(HttpMethod.GET, "/api/v1/ipa/phonemes/**", "/speaking/avatars/**")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.OPTIONS, "/**")
                                                .permitAll()
                                                .anyRequest().authenticated())
                                .formLogin(form -> form.disable())
                                .oauth2Login(oauth2 -> oauth2
                                                .userInfoEndpoint(userInfo -> userInfo
                                                                .userService(oAuth2UserService))
                                                .successHandler(oAuth2SuccessHandler)
                                                .failureHandler(oAuth2FailureHandler))
                                // ← Thêm converter vào đây
                                .oauth2ResourceServer(resource -> resource
                                                .jwt(jwt -> jwt
                                                                .jwtAuthenticationConverter(
                                                                                jwtAuthenticationConverter()))
                                                .authenticationEntryPoint(authenticationEntryPoint())
                                                .accessDeniedHandler(accessDeniedHandler()))
                                // Same JSON error body as the controllers for 401/403 raised by the filters
                                // (bad or expired token, no token, URL rule such as /actuator/** for ADMIN).
                                .exceptionHandling(errors -> errors
                                                .authenticationEntryPoint(authenticationEntryPoint())
                                                .accessDeniedHandler(accessDeniedHandler()))
                                .addFilterAfter(activeAccountFilter, BearerTokenAuthenticationFilter.class);

                return http.build();
        }

        /**
         * 401 with an {@code ErrorResponse} body; the bearer entry point still sets the WWW-Authenticate header.
         * A token that was sent but rejected gives INVALID_TOKEN, no token at all gives UNAUTHORIZED.
         */
        private AuthenticationEntryPoint authenticationEntryPoint() {
                BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
                return (request, response, ex) -> {
                        bearer.commence(request, response, ex);
                        apiErrorWriter.write(request, response, ex instanceof OAuth2AuthenticationException
                                        ? ErrorCode.INVALID_TOKEN
                                        : ErrorCode.UNAUTHORIZED);
                };
        }

        private AccessDeniedHandler accessDeniedHandler() {
                BearerTokenAccessDeniedHandler bearer = new BearerTokenAccessDeniedHandler();
                return (request, response, ex) -> {
                        bearer.handle(request, response, ex);
                        apiErrorWriter.write(request, response, ErrorCode.ACCESS_DENIED);
                };
        }

        /**
         * The Pub/Sub push token is a Google OIDC token, not one of ours; resolving it as our JWT would reject
         * the request with 401 before the controller can verify it.
         */
        @Bean
        public BearerTokenResolver bearerTokenResolver() {
                DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
                return request -> GOOGLE_PLAY_NOTIFICATIONS_PATH.equals(request.getRequestURI())
                                ? null
                                : delegate.resolve(request);
        }

        @Bean
        public JwtAuthenticationConverter jwtAuthenticationConverter() {

                JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();

                authoritiesConverter.setAuthoritiesClaimName("role");

                // Thêm prefix "ROLE_" vào trước
                // VD: "SUPER_ADMIN" → "ROLE_SUPER_ADMIN"
                // @PreAuthorize("hasRole('SUPER_ADMIN')") mới hoạt động
                authoritiesConverter.setAuthorityPrefix("ROLE_");

                JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
                converter.setJwtGrantedAuthoritiesConverter(
                                authoritiesConverter);

                return converter;
        }

        @Bean
        public DaoAuthenticationProvider authenticationProvider() {
                DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
                provider.setPasswordEncoder(passwordEncoder());
                return provider;
        }

        @Bean
        public AuthenticationManager authenticationManager(
                        AuthenticationConfiguration config) throws Exception {
                return config.getAuthenticationManager();
        }

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }

        @Bean
        public CorsConfigurationSource corsConfigurationSource() {
                CorsConfiguration config = new CorsConfiguration();
                config.setAllowedOriginPatterns(allowedOrigins);
                config.setAllowedMethods(List.of(
                                "GET", "POST", "PUT", "DELETE",
                                "PATCH", "OPTIONS"));
                config.setAllowedHeaders(List.of("*"));
                config.setAllowCredentials(false);

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
                source.registerCorsConfiguration("/**", config);
                return source;
        }

        @Bean
        public FilterRegistrationBean<Filter> privateNetworkAccessFilter() {
                FilterRegistrationBean<Filter> bean = new FilterRegistrationBean<>();
                bean.setFilter((request, response, chain) -> {
                        HttpServletRequest req = (HttpServletRequest) request;
                        HttpServletResponse res = (HttpServletResponse) response;
                        if (req.getHeader("Access-Control-Request-Private-Network") != null) {
                                res.setHeader("Access-Control-Allow-Private-Network", "true");
                        }
                        chain.doFilter(request, response);
                });
                bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
                return bean;
        }
}
