package com.example.english_app.service.admin;

import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.admin.AdminAuditLogResponse;
import com.example.english_app.entity.enums.AdminAuditAction;
import com.example.english_app.entity.enums.AdminAuditTarget;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.admin.AdminAuditStore;
import com.example.english_app.repository.admin.AdminAuditStore.Filter;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.util.EmailUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AdminAuditService {

    static final int MAX_PAGE_SIZE = 100;

    private final AdminAuditStore store;
    private final UserRepository userRepository;
    private final Clock clock;

    /**
     * Records an action by the signed-in user. Called inside the action's own transaction, so an action that rolls
     * back leaves no entry. {@code targetLabel} must not be personal data: user targets are shown by id.
     */
    @Transactional
    public void record(AdminAuditAction action, Long targetId, String targetLabel, String detail) {
        recordForActor(currentActorId(), action, targetId, targetLabel, detail);
    }

    /**
     * Records an action for an explicit actor id (used when the SecurityContext is not populated yet, such as login).
     */
    @Transactional
    public void recordForActor(Long actorId, AdminAuditAction action, Long targetId, String targetLabel, String detail) {
        store.insert(actorId, action, targetId,
                action.target() == AdminAuditTarget.USER ? null : targetLabel, detail, LocalDateTime.now(clock));
    }

    /** @throws AppException INVALID_REQUEST when from is after to */
    @Transactional(readOnly = true)
    public PageResponse<AdminAuditLogResponse> list(Long actorId, AdminAuditAction action, AdminAuditTarget targetType,
                                                    Long targetId, LocalDate from, LocalDate to, int page, int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Ngày bắt đầu phải trước ngày kết thúc");
        }
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int pageNumber = Math.max(page, 0);
        Filter filter = new Filter(actorId, action, targetType, targetId,
                from != null ? from.atStartOfDay() : null, to != null ? to.plusDays(1).atStartOfDay() : null);
        long total = store.count(filter);
        return PageResponse.<AdminAuditLogResponse>builder()
                .currentPage(pageNumber)
                .pageSize(pageSize)
                .totalPages((int) ((total + pageSize - 1) / pageSize))
                .totalElements(total)
                .content(store.page(filter, pageSize, (long) pageNumber * pageSize).stream()
                        .map(e -> new AdminAuditLogResponse(e.id(), e.createdAt(), e.actorId(), e.actorName(),
                                e.action(), e.targetType(), e.targetId(), e.targetLabel(), e.detail()))
                        .toList())
                .build();
    }

    /** Null outside a request (a scheduled job), which the log shows as the system. */
    private Long currentActorId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        if (auth.getPrincipal() instanceof Jwt jwt && jwt.getClaim("userId") instanceof Number userId) {
            return userId.longValue();
        }
        return userRepository.findByEmail(EmailUtils.normalize(auth.getName()))
                .map(user -> user.getId())
                .orElse(null);
    }
}
