package com.example.english_app.security.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.example.english_app.exception.ApiErrorWriter;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.security.filter.ActiveAccountFilter;
import com.example.english_app.security.oauth2.CustomOAuth2UserService;
import com.example.english_app.security.oauth2.OAuth2FailureHandler;
import com.example.english_app.security.oauth2.OAuth2SuccessHandler;
import com.example.english_app.security.userdetails.CustomUserDetailsService;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

        // Google Pub/Sub sends its own OIDC bearer token verified in GooglePlayPushVerifier.
        private static final String GOOGLE_PLAY_NOTIFICATIONS_PATH = "/api/v1/iap/google/notifications";
        // Apple signs the notification body itself (verified in AppStoreJwsVerifier) and sends no bearer token.
        private static final String APP_STORE_NOTIFICATIONS_PATH = "/api/v1/iap/apple/notifications";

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
                                                                "/api/v1/auth/register/verify",
                                                                "/api/v1/auth/register/resend-otp",
                                                                "/api/v1/auth/login",
                                                                "/api/v1/auth/forgot-password",
                                                                "/api/v1/auth/verify-reset-otp",
                                                                "/api/v1/auth/reset-password",
                                                                "/api/v1/auth/refresh-token",
                                                                "/api/v1/auth/oauth2/exchange",
                                                                "/api/v1/public/app-info",
                                                                "/api/v1/public/account-deletion/**",
                                                                "/api/v1/payments/vnpay-return",
                                                                "/api/v1/payments/vnpay-ipn",
                                                                GOOGLE_PLAY_NOTIFICATIONS_PATH,
                                                                APP_STORE_NOTIFICATIONS_PATH,
                                                                "/api/v1/ws/**",
                                                                "/actuator/health")
                                                .permitAll()
                                                .requestMatchers("/actuator/**")
                                                .hasRole("ADMIN")
                                                .requestMatchers(HttpMethod.OPTIONS, "/**")
                                                .permitAll()
                                                .requestMatchers("/api/v1/final-test/**")
                                                .authenticated()
                                                .requestMatchers("/api/v1/ipa/phonemes/tts/**")
                                                .authenticated()
                                                .requestMatchers(HttpMethod.GET, "/api/v1/ipa/phonemes/**", "/speaking/avatars/**")
                                                .permitAll()
                                                .anyRequest().authenticated())
                                .formLogin(form -> form.disable())
                                .oauth2Login(oauth2 -> oauth2
                                                .userInfoEndpoint(userInfo -> userInfo
                                                                .userService(oAuth2UserService))
                                                .successHandler(oAuth2SuccessHandler)
                                                .failureHandler(oAuth2FailureHandler))
                                .oauth2ResourceServer(resource -> resource
                                                .jwt(jwt -> jwt
                                                                .jwtAuthenticationConverter(
                                                                                jwtAuthenticationConverter()))
                                                .authenticationEntryPoint(authenticationEntryPoint())
                                                .accessDeniedHandler(accessDeniedHandler()))
                                .exceptionHandling(errors -> errors
                                                .authenticationEntryPoint(authenticationEntryPoint())
                                                .accessDeniedHandler(accessDeniedHandler()))
                                .addFilterAfter(activeAccountFilter, BearerTokenAuthenticationFilter.class);

                return http.build();
        }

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
                authoritiesConverter.setAuthorityPrefix("ROLE_");

                JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
                converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
                return converter;
        }

        @Bean
        public DaoAuthenticationProvider authenticationProvider(PasswordEncoder passwordEncoder) {
                DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
                provider.setPasswordEncoder(passwordEncoder);
                return provider;
        }

        @Bean
        public AuthenticationManager authenticationManager(
                        AuthenticationConfiguration config) throws Exception {
                return config.getAuthenticationManager();
        }

        @Bean
        public static PasswordEncoder passwordEncoder() {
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
