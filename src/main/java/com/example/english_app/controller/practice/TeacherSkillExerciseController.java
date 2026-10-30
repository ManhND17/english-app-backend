package com.example.english_app.controller.practice;

import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.practice.SkillExerciseSummaryResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.service.practice.SkillPracticeTeacherService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/teacher/skill-exercises")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TEACHER', 'ADMIN')")
@Tag(name = "Teacher Skill Exercises", description = "Bài luyện Đọc, Nghe, Ngữ pháp đã xuất bản để giao bài tập")
public class TeacherSkillExerciseController {

    private final SkillPracticeTeacherService teacherService;

    @GetMapping
    @Operation(summary = "Bài luyện đã xuất bản để giao",
            description = "Chọn một bài làm nội dung bài tập loại READING, LISTENING hoặc GRAMMAR (refId = id bài). "
                    + "Bài đã giao giữ nguyên phiên bản, kể cả khi Admin xuất bản bản mới. page bắt đầu từ 0. "
                    + "keyword: một phần tiêu đề, không phân biệt hoa thường.")
    public ResponseEntity<ApiResponse<PageResponse<SkillExerciseSummaryResponse>>> catalog(
            @RequestParam(required = false) PracticeSkill skill,
            @RequestParam(required = false) CefrLevel cefr,
            @RequestParam(required = false) Short topicId,
            @RequestParam(required = false) Short grammarPointId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(ApiResponse.success(
                teacherService.catalog(skill, cefr, topicId, grammarPointId, keyword, page, size)));
    }
}
