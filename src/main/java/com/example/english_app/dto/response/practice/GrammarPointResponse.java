package com.example.english_app.dto.response.practice;

import com.example.english_app.entity.enums.CefrLevel;

public record GrammarPointResponse(
        Short id,
        String code,
        String nameVi,
        String nameEn,
        CefrLevel cefrLevel,
        String summaryVi,
        Short sortOrder,
        GrammarPointReferenceResponse reference) {
}
