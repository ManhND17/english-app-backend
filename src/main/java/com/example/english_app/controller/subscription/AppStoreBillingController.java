package com.example.english_app.controller.subscription;

import com.example.english_app.dto.request.billing.AppStoreNotificationRequest;
import com.example.english_app.dto.request.billing.AppStoreVerifyRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.billing.AppStoreProductsResponse;
import com.example.english_app.dto.response.billing.StoreSubscriptionResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.subscription.appstore.AppStoreBillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/iap/apple")
@RequiredArgsConstructor
@Tag(name = "App Store Billing", description = "Mua gói PREMIUM / PRO_MAX trong app iOS qua App Store (StoreKit 2)")
public class AppStoreBillingController {

    private final AppStoreBillingService billingService;
    private final UserRepository userRepository;

    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Danh sách sản phẩm bán trên App Store",
            description = "App dùng productId để tải giá từ App Store và truyền appAccountToken khi mua.")
    @GetMapping("/products")
    public ResponseEntity<ApiResponse<AppStoreProductsResponse>> products(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(billingService.products(currentUser(authentication).getId())));
    }

    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Xác minh giao dịch App Store và kích hoạt gói",
            description = "Gọi sau mỗi giao dịch purchased/restored với Transaction.jwsRepresentation. Chỉ gọi "
                    + "finishTransaction khi API trả thành công. Gọi lặp lại với cùng giao dịch là an toàn.")
    @PostMapping("/verify")
    public ResponseEntity<ApiResponse<StoreSubscriptionResponse>> verify(
            @Valid @RequestBody AppStoreVerifyRequest request, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                billingService.verify(currentUser(authentication).getId(), request)));
    }

    @Operation(summary = "Nhận App Store Server Notifications V2",
            description = "Chỉ dành cho Apple. Xác thực bằng chữ ký JWS trong signedPayload, "
                    + "không dùng JWT người dùng.")
    @PostMapping("/notifications")
    public ResponseEntity<Void> notifications(@RequestBody(required = false) AppStoreNotificationRequest request) {
        billingService.handleNotification(request);
        return ResponseEntity.ok().build();
    }

    private User currentUser(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND));
    }
}
