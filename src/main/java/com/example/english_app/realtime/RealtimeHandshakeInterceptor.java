package com.example.english_app.realtime;

import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class RealtimeHandshakeInterceptor implements HandshakeInterceptor {

    private final RealtimeTicketService ticketService;
    private final UserRepository userRepository;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String ticket = UriComponentsBuilder.fromUri(request.getURI())
                .build()
                .getQueryParams()
                .getFirst("ticket");

        if (ticket == null || ticket.isBlank()) {
            log.warn("WebSocket handshake rejected: missing ticket parameter");
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        Optional<Long> userIdOpt = ticketService.consumeTicket(ticket);
        if (userIdOpt.isEmpty()) {
            log.warn("WebSocket handshake rejected: invalid or expired ticket");
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }

        Long userId = userIdOpt.get();
        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty() || !userOpt.get().getIsActive()) {
            log.warn("WebSocket handshake rejected: user {} not found or inactive", userId);
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        }

        attributes.put("userId", userId);
        log.debug("WebSocket handshake authenticated for user {}", userId);
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // No-op
    }
}

