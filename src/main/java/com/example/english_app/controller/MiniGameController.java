package com.example.english_app.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.english_app.dto.request.MinigameRoundStartRequest;
import com.example.english_app.dto.request.QuestionAnswerRequest;
import com.example.english_app.dto.response.AnswerResultResponse;
import com.example.english_app.dto.response.ApiResponse;
import com.example.english_app.dto.response.MinigameRoundResponse;
import com.example.english_app.dto.response.RoundResultResponse;
import com.example.english_app.service.gamification.MinigameRoundService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/vocabularies/minigames")
@RequiredArgsConstructor
@Tag(name = "Mini Game", description = "Word rounds: four questions built and graded by the backend.")
public class MiniGameController {

    private final MinigameRoundService minigameRoundService;

    @PostMapping("/rounds")
    @Operation(summary = "Start a word round", description = "Returns the student's open round of the word if there is one")
    public ResponseEntity<ApiResponse<MinigameRoundResponse>> startRound(
            @Valid @RequestBody MinigameRoundStartRequest request) {
        return ResponseEntity.ok(ApiResponse.success(minigameRoundService.start(request)));
    }

    @GetMapping("/rounds/{roundId}")
    @Operation(summary = "Get a word round", description = "Answered questions and the question to play now")
    public ResponseEntity<ApiResponse<MinigameRoundResponse>> getRound(@PathVariable Long roundId) {
        return ResponseEntity.ok(ApiResponse.success(minigameRoundService.get(roundId)));
    }

    @PostMapping("/rounds/{roundId}/questions/{questionId}/answer")
    @Operation(summary = "Answer the current question",
            description = "Graded by the backend; resending the same attemptId returns the stored result")
    public ResponseEntity<ApiResponse<AnswerResultResponse>> answer(@PathVariable Long roundId,
            @PathVariable Long questionId, @Valid @RequestBody QuestionAnswerRequest request) {
        return ResponseEntity.ok(ApiResponse.success(minigameRoundService.answer(roundId, questionId, request)));
    }

    @PostMapping("/rounds/{roundId}/complete")
    @Operation(summary = "Complete a word round",
            description = "After all four answers: score, the word's next review and the topic progress")
    public ResponseEntity<ApiResponse<RoundResultResponse>> completeRound(@PathVariable Long roundId) {
        return ResponseEntity.ok(ApiResponse.success(minigameRoundService.complete(roundId)));
    }
}
