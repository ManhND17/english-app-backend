package com.example.english_app.controller.chat;

import com.example.english_app.dto.chat.RealtimeTicketResponse;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.realtime.RealtimeTicketService;
import com.example.english_app.repository.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/realtime")
@RequiredArgsConstructor
@Tag(name = "Realtime", description = "WebSocket Ticket API")
public class RealtimeController {

    private final RealtimeTicketService ticketService;
    private final UserRepository userRepository;

    @PostMapping("/ticket")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Lấy vé một lần để kết nối WebSocket", description = "Vé có hạn 30 giây và chỉ sử dụng được 1 lần.")
    public ResponseEntity<ApiResponse<RealtimeTicketResponse>> createTicket(Authentication authentication) {
        Long userId = extractUserId(authentication);
        RealtimeTicketResponse response = ticketService.createTicket(userId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    private Long extractUserId(Authentication authentication) {
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            Number id = jwt.getClaim("userId");
            if (id != null) {
                return id.longValue();
            }
            try {
                return Long.parseLong(jwt.getSubject());
            } catch (NumberFormatException ignored) {
            }
        }
        // Fallback to email lookup
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found: " + authentication.getName()))
                .getId();
    }
}

