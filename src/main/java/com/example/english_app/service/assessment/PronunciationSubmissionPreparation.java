package com.example.english_app.service.assessment;

import com.example.english_app.dto.response.PlacementPronunciationAnswerResponse;

public record PronunciationSubmissionPreparation(
        String referenceText,
        PlacementPronunciationAnswerResponse replayResponse) {
}

