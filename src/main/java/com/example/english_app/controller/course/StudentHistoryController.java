package com.example.english_app.controller.course;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.course.StudentHistoryResponses.RoadmapHistoryItem;
import com.example.english_app.dto.response.course.StudentHistoryResponses.TestDetail;
import com.example.english_app.dto.response.course.StudentHistoryResponses.TestHistoryItem;
import com.example.english_app.dto.response.roadmap.RoadmapProgressResponse;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.adaptive.roadmap.RoadmapLearnerView;
import com.example.english_app.service.course.StudentHistoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The signed-in student's own roadmaps and tests, the same data teachers see on the student page. The student is
 * always the account of the token: there is no student id to pass, and another student's roadmap version or test
 * session is not found.
 */
@RestController
@RequestMapping("/api/v1/student/history")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Student history", description = "Lộ trình và bài kiểm tra của chính học viên")
public class StudentHistoryController {

    private final StudentHistoryService historyService;
    private final RoadmapLearnerView roadmapLearnerView;

    @Operation(summary = "Các lộ trình của tôi", description = "Mới nhất trước, lộ trình hiện tại có current = true.")
    @GetMapping("/roadmaps")
    public ResponseEntity<ApiResponse<List<RoadmapHistoryItem>>> roadmaps(Authentication authentication) {
        return ok(historyService.ownRoadmaps(userId(authentication)));
    }

    @Operation(summary = "Một lộ trình của tôi", description = "Các tuần và module với tiến độ đã lưu của phiên bản đó.")
    @GetMapping("/roadmaps/{version}")
    public ResponseEntity<ApiResponse<RoadmapProgressResponse>> roadmap(
            Authentication authentication, @PathVariable int version) {
        return ok(roadmapLearnerView.of(historyService.ownRoadmap(userId(authentication), version)));
    }

    @Operation(summary = "Các bài kiểm tra của tôi", description = "Đầu vào và cuối khóa, mới nhất trước, kể cả bài bỏ dở và bỏ qua.")
    @GetMapping("/tests")
    public ResponseEntity<ApiResponse<List<TestHistoryItem>>> tests(Authentication authentication) {
        return ok(historyService.ownTests(userId(authentication)));
    }

    @Operation(summary = "Chi tiết một bài kiểm tra của tôi", description = "Từng câu: nội dung, đáp án đã chọn, đáp án đúng, giải thích.")
    @GetMapping("/tests/{sessionId}")
    public ResponseEntity<ApiResponse<TestDetail>> test(Authentication authentication, @PathVariable Long sessionId) {
        return ok(historyService.ownTest(userId(authentication), sessionId));
    }

    private static <T> ResponseEntity<ApiResponse<T>> ok(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(body));
    }

    private Long userId(Authentication authentication) {
        Jwt jwt = (Jwt) authentication.getPrincipal();
        Number id = jwt.getClaim("userId");
        if (id == null) throw ErrorCode.UNAUTHORIZED.toException();
        return id.longValue();
    }
}
