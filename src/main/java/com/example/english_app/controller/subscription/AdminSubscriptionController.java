package com.example.english_app.controller.subscription;

import com.example.english_app.dto.request.subscription.GrantSubscriptionRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionSummaryResponse;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.service.subscription.AdminSubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/subscriptions")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Subscriptions", description = "Learners' paid plans: list, counters, grant by hand, cancel")
public class AdminSubscriptionController {

    private final AdminSubscriptionService adminSubscriptionService;

    @Operation(summary = "Subscriptions, newest first",
            description = "keyword: learner name or email; state: ACTIVE, EXPIRED, CANCELLED, PENDING_PAYMENT")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AdminSubscriptionResponse>>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) PlanName plan,
            @RequestParam(required = false) String state,
            Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(adminSubscriptionService.list(keyword, plan, state, pageable)));
    }

    @Operation(summary = "Counters: learners per paid plan, ending within 7 days, started this month")
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AdminSubscriptionSummaryResponse>> summary() {
        return ResponseEntity.ok(ApiResponse.success(adminSubscriptionService.summary()));
    }

    @Operation(summary = "Grant a paid plan by hand; extends the learner's running period of the same plan")
    @PostMapping
    public ResponseEntity<ApiResponse<AdminSubscriptionResponse>> grant(@Valid @RequestBody GrantSubscriptionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(adminSubscriptionService.grant(request), "Đã cấp gói"));
    }

    @Operation(summary = "End a running plan now (not for Google Play purchases)")
    @PostMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<AdminSubscriptionResponse>> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(adminSubscriptionService.cancel(id), "Đã kết thúc gói"));
    }
}
