package com.example.english_app.controller.practice;

import com.example.english_app.dto.request.practice.SkillExerciseSubmitRequest;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.practice.CurrentSkillExerciseResponse;
import com.example.english_app.dto.response.practice.SkillExerciseAttemptResponse;
import com.example.english_app.dto.response.practice.SkillExerciseAttemptSummaryResponse;
import com.example.english_app.dto.response.practice.SkillExerciseResultResponse;
import com.example.english_app.dto.response.practice.SkillExerciseSummaryResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.practice.SkillExerciseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/skill-exercises")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
@Tag(name = "Skill Exercise", description = "Reading, listening and grammar exercises: browse, attempt, submit, history.")
public class SkillExerciseController {

    private final SkillExerciseService skillExerciseService;
    private final UserRepository userRepository;

    @GetMapping
    @Operation(summary = "Published exercises",
            description = "With the student's best score on each; with a skill, those at the student's level come first. "
                    + "keyword: part of the title, case-insensitive")
    public ResponseEntity<ApiResponse<PageResponse<SkillExerciseSummaryResponse>>> list(
            @RequestParam(required = false) PracticeSkill skill,
            @RequestParam(required = false) CefrLevel cefr,
            @RequestParam(required = false) Short topicId,
            @RequestParam(required = false) Short grammarPointId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(ApiResponse.success(skillExerciseService.list(
                currentStudentId(), skill, cefr, topicId, grammarPointId, keyword, page, size)));
    }

    @GetMapping("/{exerciseId}/current")
    @Operation(summary = "Find the current published exercise",
            description = "If the exercise was archived and replaced by a newer published version, returns that version's ID; "
                    + "otherwise returns the same ID if it is published.")
    public ResponseEntity<ApiResponse<CurrentSkillExerciseResponse>> current(@PathVariable Long exerciseId) {
        Long currentId = skillExerciseService.findCurrentPublishedId(exerciseId);
        return ResponseEntity.ok(ApiResponse.success(new CurrentSkillExerciseResponse(currentId)));
    }

    @PostMapping("/{exerciseId}/attempts")
    @Operation(summary = "Start an attempt",
            description = "Returns the open attempt if there is one. Questions come without answers; listening without transcript")
    public ResponseEntity<ApiResponse<SkillExerciseAttemptResponse>> start(@PathVariable Long exerciseId) {
        return ResponseEntity.ok(ApiResponse.success(skillExerciseService.start(currentStudentId(), exerciseId)));
    }

    @PostMapping("/attempts/{attemptId}/submit")
    @Operation(summary = "Submit an attempt",
            description = "Graded at once: score, right answers, explanations, transcript. Resending returns the stored result; "
                    + "409 EXERCISE_CHANGED if the exercise was replaced meanwhile")
    public ResponseEntity<ApiResponse<SkillExerciseResultResponse>> submit(@PathVariable Long attemptId,
            @Valid @RequestBody SkillExerciseSubmitRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                skillExerciseService.submit(currentStudentId(), attemptId, request)));
    }

    @GetMapping("/attempts")
    @Operation(summary = "Attempt history", description = "The student's submitted attempts, newest first")
    public ResponseEntity<ApiResponse<PageResponse<SkillExerciseAttemptSummaryResponse>>> history(
            @RequestParam(required = false) PracticeSkill skill,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(ApiResponse.success(
                skillExerciseService.history(currentStudentId(), skill, page, size)));
    }

    @GetMapping("/attempts/{attemptId}")
    @Operation(summary = "Result of a submitted attempt", description = "An open attempt is continued with Start instead")
    public ResponseEntity<ApiResponse<SkillExerciseResultResponse>> result(@PathVariable Long attemptId) {
        return ResponseEntity.ok(ApiResponse.success(skillExerciseService.getResult(currentStudentId(), attemptId)));
    }

    private Long currentStudentId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException()).getId();
    }
}
