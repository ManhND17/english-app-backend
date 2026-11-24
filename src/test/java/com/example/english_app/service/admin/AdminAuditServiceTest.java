package com.example.english_app.service.admin;

import com.example.english_app.config.AppTimeZone;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.admin.AdminAuditLogResponse;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.AdminAuditTarget;
import com.example.english_app.exception.AppException;
import com.example.english_app.repository.admin.AdminAuditStore;
import com.example.english_app.repository.admin.AdminAuditStore.Entry;
import com.example.english_app.repository.admin.AdminAuditStore.Filter;
import com.example.english_app.repository.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminAuditServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 24, 9, 30);

    private final AdminAuditStore store = mock(AdminAuditStore.class);
    private final AdminAuditService service = new AdminAuditService(store, mock(UserRepository.class),
            Clock.fixed(ZonedDateTime.of(NOW, AppTimeZone.ZONE).toInstant(), AppTimeZone.ZONE));

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void recordsTheSignedInAdminFromTheTokenClaim() {
        signIn(42L);

        service.record(AdminAuditAction.COURSE_DELETED, 7L, "IELTS 6.5", null);

        verify(store).insert(42L, AdminAuditAction.COURSE_DELETED, 7L, "IELTS 6.5", null, NOW);
    }

    @Test
    void neverStoresALabelForAUserTarget() {
        signIn(42L);

        service.record(AdminAuditAction.USER_DEACTIVATED, 9L, "Nguyễn Văn A", null);

        verify(store).insert(42L, AdminAuditAction.USER_DEACTIVATED, 9L, null, null, NOW);
    }

    @Test
    void anActionWithoutASignedInUserIsRecordedAsTheSystem() {
        service.record(AdminAuditAction.COURSE_STATUS_CHANGED, 3L, "A2", "ENROLLING → IN_PROGRESS");

        verify(store).insert(null, AdminAuditAction.COURSE_STATUS_CHANGED, 3L, "A2", "ENROLLING → IN_PROGRESS", NOW);
    }

    @Test
    void listCapsThePageSizeAndFiltersWholeDays() {
        when(store.count(any())).thenReturn(250L);
        when(store.page(any(), anyInt(), anyLong())).thenReturn(List.of(new Entry(1, NOW, 42L, "Admin",
                AdminAuditAction.USER_CREATED, AdminAuditTarget.USER, 9L, null, "Vai trò TEACHER")));

        PageResponse<AdminAuditLogResponse> page = service.list(null, null, AdminAuditTarget.USER, null,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 24), 1, 500);

        ArgumentCaptor<Filter> filter = ArgumentCaptor.forClass(Filter.class);
        verify(store).page(filter.capture(), eq(100), eq(100L));
        assertThat(filter.getValue().from()).isEqualTo(LocalDate.of(2026, 11, 1).atStartOfDay());
        assertThat(filter.getValue().to()).isEqualTo(LocalDate.of(2026, 11, 25).atStartOfDay());
        assertThat(page.getPageSize()).isEqualTo(100);
        assertThat(page.getTotalPages()).isEqualTo(3);
        assertThat(page.getContent()).singleElement().satisfies(entry -> assertThat(entry.actorName()).isEqualTo("Admin"));
    }

    @Test
    void rejectsARangeThatEndsBeforeItStarts() {
        assertThatThrownBy(() -> service.list(null, null, null, null, LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 11, 1), 0, 20)).isInstanceOf(AppException.class);
    }

    private static void signIn(long userId) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("admin@example.com")
                .claim("userId", userId).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
}
