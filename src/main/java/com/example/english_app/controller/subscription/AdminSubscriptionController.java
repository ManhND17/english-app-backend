package com.example.english_app.controller.subscription;

import com.example.english_app.dto.request.subscription.GrantSubscriptionRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionResponse;
import com.example.english_app.dto.response.subscription.AdminSubscriptionSummaryResponse;
import com.example.english_app.dto.response.subscription.SubscriptionInsightsResponse;
import com.example.english_app.entity.enums.PlanName;
import com.example.english_app.service.subscription.AdminSubscriptionService;
import com.example.english_app.service.subscription.SubscriptionInsightsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/admin/subscriptions")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin Subscriptions", description = "Learners' paid plans: list, counters, grant by hand, cancel")
public class AdminSubscriptionController {

    private final AdminSubscriptionService adminSubscriptionService;
    private final SubscriptionInsightsService insightsService;

    @Operation(summary = "Subscriptions, newest first",
            description = "keyword: learner name or email; state: ACTIVE, EXPIRED, CANCELLED, PENDING_PAYMENT; "
                    + "from/to: days the subscription started in; flag: NO_RENEW, PAYMENT_ISSUE, UNACKNOWLEDGED, "
                    + "ADMIN_ENDING, INACTIVE; includeSandbox=false hides license-tester purchases")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AdminSubscriptionResponse>>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) PlanName plan,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String flag,
            @RequestParam(defaultValue = "true") boolean includeSandbox,
            Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(adminSubscriptionService.list(
                new AdminSubscriptionService.Filter(keyword, plan, state, from, to, flag, includeSandbox), pageable)));
    }

    @Operation(summary = "Statistics of Google Play plans for a period, compared with the period before",
            description = "from/to default to the last 30 days (at most 366); includeSandbox also counts "
                    + "license-tester purchases")
    @GetMapping("/insights")
    public ResponseEntity<ApiResponse<SubscriptionInsightsResponse>> insights(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean includeSandbox) {
        return ResponseEntity.ok(ApiResponse.success(insightsService.insights(from, to, includeSandbox)));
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
