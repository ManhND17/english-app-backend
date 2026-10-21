package com.example.english_app.controller.gamification;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.english_app.dto.request.MinigameRoundStartRequest;
import com.example.english_app.dto.request.QuestionAnswerRequest;
import com.example.english_app.dto.response.AnswerResultResponse;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.MinigameRoundResponse;
import com.example.english_app.dto.response.PageResponse;
import com.example.english_app.dto.response.TopicHistoryResponse;
import com.example.english_app.dto.response.WordListResponse;
import com.example.english_app.service.gamification.MinigameRoundService;
import com.example.english_app.service.gamification.TopicProgressService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequestMapping("/api/v1/vocabularies")
@RequiredArgsConstructor
@Tag(name = "Mini Game", description = "Word rounds built and graded by the backend, word lists and topic history.")
public class MiniGameController {

    private final MinigameRoundService minigameRoundService;
    private final TopicProgressService topicProgressService;

    @PostMapping("/minigames/rounds")
    @Operation(summary = "Start a word round", description = "Returns the student's open round of the word if there is one")
    public ResponseEntity<ApiResponse<MinigameRoundResponse>> startRound(
            @Valid @RequestBody MinigameRoundStartRequest request) {
        return ResponseEntity.ok(ApiResponse.success(minigameRoundService.start(request)));
    }

    @GetMapping("/minigames/rounds")
    @Operation(summary = "Round history", description = "The student's word rounds, newest first; filter by word and/or topic")
    public ResponseEntity<ApiResponse<PageResponse<MinigameRoundResponse>>> roundHistory(
            @RequestParam(required = false) Long vocabularyId,
            @RequestParam(required = false) Short topicId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(ApiResponse.success(minigameRoundService.history(vocabularyId, topicId, page, size)));
    }

    @GetMapping("/minigames/rounds/{roundId}")
    @Operation(summary = "Get a word round", description = "Answered questions and the question to play now")
    public ResponseEntity<ApiResponse<MinigameRoundResponse>> getRound(@PathVariable Long roundId) {
        return ResponseEntity.ok(ApiResponse.success(minigameRoundService.get(roundId)));
    }

    @PostMapping("/minigames/rounds/{roundId}/questions/{questionId}/answer")
    @Operation(summary = "Answer the current question",
            description = "Graded by the backend; resending the same attemptId returns the stored result")
    public ResponseEntity<ApiResponse<AnswerResultResponse>> answer(@PathVariable Long roundId,
            @PathVariable Long questionId, @Valid @RequestBody QuestionAnswerRequest request) {
        return ResponseEntity.ok(ApiResponse.success(minigameRoundService.answer(roundId, questionId, request)));
    }

    @PostMapping("/minigames/rounds/{roundId}/complete")
    @Operation(summary = "Complete a word round",
            description = "After all four answers: score, the word's next review and the topic progress")
    public ResponseEntity<ApiResponse<MinigameRoundResponse>> completeRound(@PathVariable Long roundId) {
        return ResponseEntity.ok(ApiResponse.success(minigameRoundService.complete(roundId)));
    }

    @GetMapping("/topics/{topicId}/words")
    @Operation(summary = "Words of a topic", description = "Published words with the student's status of each (free play)")
    public ResponseEntity<ApiResponse<WordListResponse>> topicWords(@PathVariable Short topicId) {
        return ResponseEntity.ok(ApiResponse.success(topicProgressService.topicWords(topicId)));
    }

    @GetMapping("/topics/{topicId}/history")
    @Operation(summary = "Topic history", description = "Progress, average score, XP, words often wrong and recent rounds")
    public ResponseEntity<ApiResponse<TopicHistoryResponse>> topicHistory(@PathVariable Short topicId) {
        return ResponseEntity.ok(ApiResponse.success(topicProgressService.history(topicId)));
    }
}
