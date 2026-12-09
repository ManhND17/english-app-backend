package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.GrammarPointReferenceResponse;
import com.example.english_app.dto.response.practice.GrammarPointResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class GrammarPointService {

    private static final TypeReference<List<GrammarPointReferenceResponse.Item>> ITEMS = new TypeReference<>() { };

    private final GrammarPointRepository grammarPointRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<GrammarPointResponse> activeGrammarPoints(CefrLevel cefrLevel) {
        List<GrammarPoint> grammarPoints = cefrLevel == null
                ? grammarPointRepository.findAllByIsActiveTrueOrderByCefrLevelAscSortOrderAscIdAsc()
                : grammarPointRepository.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(cefrLevel);
        return grammarPoints.stream().map(this::toResponse).toList();
    }

    private GrammarPointResponse toResponse(GrammarPoint grammarPoint) {
        return new GrammarPointResponse(
                grammarPoint.getId(),
                grammarPoint.getCode(),
                grammarPoint.getNameVi(),
                grammarPoint.getNameEn(),
                grammarPoint.getCefrLevel(),
                grammarPoint.getSummaryVi(),
                grammarPoint.getSortOrder(),
                reference(grammarPoint));
    }

    private GrammarPointReferenceResponse reference(GrammarPoint grammarPoint) {
        if (grammarPoint.getReferenceSource() == null) {
            return null;
        }
        return new GrammarPointReferenceResponse(grammarPoint.getReferenceSource(),
                items(grammarPoint.getCode(), grammarPoint.getReferenceItems()), grammarPoint.getReferenceNote());
    }

    private List<GrammarPointReferenceResponse.Item> items(String code, String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, ITEMS);
        } catch (JsonProcessingException exception) {
            log.warn("Unreadable reference_items on grammar point {}", code, exception);
            return List.of();
        }
    }
}
