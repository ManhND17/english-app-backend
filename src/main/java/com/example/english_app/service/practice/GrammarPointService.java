package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.GrammarPointResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.repository.practice.GrammarPointRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class GrammarPointService {

    private final GrammarPointRepository grammarPointRepository;

    @Transactional(readOnly = true)
    public List<GrammarPointResponse> activeGrammarPoints(CefrLevel cefrLevel) {
        List<GrammarPoint> grammarPoints = cefrLevel == null
                ? grammarPointRepository.findAllByIsActiveTrueOrderByCefrLevelAscSortOrderAscIdAsc()
                : grammarPointRepository.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(cefrLevel);
        return grammarPoints.stream().map(GrammarPointService::toResponse).toList();
    }

    private static GrammarPointResponse toResponse(GrammarPoint grammarPoint) {
        return new GrammarPointResponse(
                grammarPoint.getId(),
                grammarPoint.getCode(),
                grammarPoint.getNameVi(),
                grammarPoint.getNameEn(),
                grammarPoint.getCefrLevel(),
                grammarPoint.getSummaryVi(),
                grammarPoint.getSortOrder());
    }
}
