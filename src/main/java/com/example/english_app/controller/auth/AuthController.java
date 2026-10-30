package com.example.english_app.controller.auth;

import org.springframework.util.StringUtils;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.dto.request.RefreshTokenRequest;
import com.example.english_app.dto.request.ChangePasswordRequest;
import com.example.english_app.dto.request.LoginRequest;
import com.example.english_app.dto.request.OAuth2ExchangeRequest;
import com.example.english_app.dto.request.RegisterRequest;
import com.example.english_app.dto.request.ResetPasswordRequest;
import com.example.english_app.dto.request.VerifyOtpRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.AuthResponse;
import com.example.english_app.dto.response.RegisterOtpResponse;
import com.example.english_app.dto.response.VerifyResetOtpResponse;
import com.example.english_app.service.auth.AuthService;
import com.example.english_app.service.auth.PasswordResetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Auth", description = "Xác thực người dùng")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    @Operation(summary = "Đăng ký (bước 1): kiểm tra thông tin, gửi mã OTP 6 số qua email; chưa tạo tài khoản")
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegisterOtpResponse>> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.ok(ApiResponse.success(authService.register(request),
                "Mã OTP xác minh email đã được gửi"));
    }

    @Operation(summary = "Đăng ký (bước 2): xác minh mã OTP, tạo tài khoản và đăng nhập")
    @PostMapping("/register/verify")
    public ResponseEntity<ApiResponse<AuthResponse>> verifyRegistration(@Valid @RequestBody VerifyOtpRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                authService.verifyRegistration(request.getEmail(), request.getOtp()), "Đăng ký thành công"));
    }

    @Operation(summary = "Đăng ký: gửi lại mã OTP cho lượt đăng ký đang chờ xác minh")
    @PostMapping("/register/resend-otp")
    public ResponseEntity<ApiResponse<RegisterOtpResponse>> resendRegisterOtp(@RequestParam String email) {
        return ResponseEntity.ok(ApiResponse.success(authService.resendRegisterOtp(email),
                "Mã OTP mới đã được gửi"));
    }

    @Operation(summary = "Đăng nhập hệ thống")
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(ApiResponse.success(authService.login(request)));
    }

    @Operation(summary = "Đổi mã xác thực OAuth2 lấy token")
    @PostMapping("/oauth2/exchange")
    public ResponseEntity<ApiResponse<AuthResponse>> exchangeOAuth2Code(@Valid @RequestBody OAuth2ExchangeRequest request) {
        return ResponseEntity.ok(ApiResponse.success(authService.exchangeOAuth2Code(request)));
    }

    @Operation(summary = "Quên mật khẩu (bước 1): gửi mã OTP 6 số qua email")
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@RequestParam String email) {
        passwordResetService.forgotPassword(email);
        return ResponseEntity.ok(ApiResponse.success("Nếu email đã đăng ký, mã OTP đặt lại mật khẩu đã được gửi tới email đó"));
    }

    @Operation(summary = "Quên mật khẩu (bước 2): xác minh mã OTP, nhận resetToken")
    @PostMapping("/verify-reset-otp")
    public ResponseEntity<ApiResponse<VerifyResetOtpResponse>> verifyResetOtp(@Valid @RequestBody VerifyOtpRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                passwordResetService.verifyOtp(request.getEmail(), request.getOtp()), "Mã OTP hợp lệ"));
    }

    @Operation(summary = "Quên mật khẩu (bước 3): đặt mật khẩu mới bằng resetToken")
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request.getToken(), request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.success("Đặt lại mật khẩu thành công"));
    }

    @Operation(summary = "Đổi mật khẩu")
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/change-password")
    public ResponseEntity<ApiResponse<AuthResponse>> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request) {
        // Every earlier token (this device's included) is revoked; the new pair keeps this session signed in.
        return ResponseEntity.ok(ApiResponse.success(
                authService.changePassword(authentication.getName(), request), "Đổi mật khẩu thành công"));
    }

    @Operation(summary = "Làm mới Access Token",
            description = "Body {\"refreshToken\": \"...\"}. Query ?refreshToken= còn nhận tạm cho app bản cũ, sẽ bỏ.")
    @PostMapping("/refresh-token")
    public ResponseEntity<ApiResponse<AuthResponse>> refreshToken(
            @RequestBody(required = false) RefreshTokenRequest body,
            @RequestParam(name = "refreshToken", required = false) String legacyParam) {
        return ResponseEntity.ok(ApiResponse.success(authService.refreshToken(refreshTokenOf(body, legacyParam))));
    }

    @Operation(summary = "Đăng xuất hệ thống",
            description = "Body {\"refreshToken\": \"...\"}. Query ?refreshToken= còn nhận tạm cho app bản cũ, sẽ bỏ.")
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestBody(required = false) RefreshTokenRequest body,
            @RequestParam(name = "refreshToken", required = false) String legacyParam) {
        authService.logout(refreshTokenOf(body, legacyParam));
        return ResponseEntity.ok(ApiResponse.success("Đăng xuất thành công"));
    }

    /** The body wins; the query parameter is only read for clients built before the body was accepted. */
    private static String refreshTokenOf(RefreshTokenRequest body, String legacyParam) {
        String token = body != null && StringUtils.hasText(body.refreshToken()) ? body.refreshToken() : legacyParam;
        if (!StringUtils.hasText(token)) {
            throw ErrorCode.MISSING_PARAMETER.toException();
        }
        return token.trim();
    }

}
