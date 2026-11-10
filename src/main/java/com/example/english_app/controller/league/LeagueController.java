package com.example.english_app.controller.league;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.league.MyLeagueResponse;
import com.example.english_app.entity.user.User;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.league.LeagueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "League", description = "Giải đấu hằng tuần theo nhóm cùng hạng")
public class LeagueController {

    private final LeagueService leagueService;
    private final UserRepository userRepository;

    @Operation(summary = "Giải đấu tuần này của tôi",
            description = "Hạng hiện tại, nhóm khoảng 30 người, vùng lên hạng và xuống hạng, kết quả tuần trước. Học viên có XP lần đầu trong tuần sẽ được xếp vào nhóm khi gọi API này.")
    @GetMapping("/api/v1/leagues/me")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<MyLeagueResponse>> myLeague() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Long userId = userRepository.findByEmail(email).map(User::getId).orElse(null);
        return ResponseEntity.ok(ApiResponse.success(leagueService.myLeague(userId)));
    }
}
