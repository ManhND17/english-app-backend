package com.example.english_app.dto.response.practice;

import java.util.List;

public record GrammarPointReferenceResponse(String sourceCode, List<Item> items, String note) {

    public record Item(String id, String code, String item, String sentenceType, String cefrj, String coreInventory,
                       String egp) {
    }
}
