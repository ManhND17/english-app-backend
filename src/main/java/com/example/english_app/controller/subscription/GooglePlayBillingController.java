package com.example.english_app.controller.subscription;

import com.example.english_app.dto.request.billing.GooglePlayVerifyRequest;
import com.example.english_app.dto.request.billing.PubSubPushRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.billing.GooglePlayProductsResponse;
import com.example.english_app.dto.response.billing.StoreSubscriptionResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.googleplay.GooglePlayBillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/iap/google")
@RequiredArgsConstructor
@Tag(name = "Google Play Billing", description = "Mua gói PREMIUM / PRO_MAX trong app Android qua Google Play Billing")
public class GooglePlayBillingController {

    private final GooglePlayBillingService billingService;
    private final UserRepository userRepository;

    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Danh sách sản phẩm bán trên Google Play",
            description = "App dùng productId để tải giá từ Google Play và truyền obfuscatedAccountId khi mua.")
    @GetMapping("/products")
    public ResponseEntity<ApiResponse<GooglePlayProductsResponse>> products(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(billingService.products(currentUser(authentication).getId())));
    }

    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Xác minh giao dịch Google Play và kích hoạt gói",
            description = "Gọi sau mỗi giao dịch purchased/restored. Chỉ gọi completePurchase khi API trả thành công. "
                    + "Gọi lặp lại với cùng purchaseToken là an toàn.")
    @PostMapping("/verify")
    public ResponseEntity<ApiResponse<StoreSubscriptionResponse>> verify(
            @Valid @RequestBody GooglePlayVerifyRequest request, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                billingService.verify(currentUser(authentication).getId(), request)));
    }

    @Operation(summary = "Nhận Real-time developer notifications (Cloud Pub/Sub push)",
            description = "Chỉ dành cho Google Pub/Sub. Xác thực bằng OIDC token của push subscription, không dùng JWT người dùng.")
    @PostMapping("/notifications")
    public ResponseEntity<Void> notifications(
            @Parameter(hidden = true) @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false)
            String authorization,
            @RequestBody(required = false) PubSubPushRequest request) {
        billingService.handlePush(authorization, request);
        return ResponseEntity.noContent().build();
    }

    private User currentUser(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
    }
}
