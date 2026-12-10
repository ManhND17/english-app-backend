package com.example.english_app.service.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.repository.practice.GrammarPointRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class GrammarPointServiceTest {

    private final GrammarPointRepository grammarPoints = mock(GrammarPointRepository.class);
    private final GrammarPointService service = new GrammarPointService(grammarPoints, new ObjectMapper());

    @Test
    void returnsEveryActivePointInRepositoryOrderWhenCefrIsOmitted() {
        when(grammarPoints.findAllByIsActiveTrueOrderByCefrLevelAscSortOrderAscIdAsc()).thenReturn(List.of(
                point((short) 1, "PRESENT_SIMPLE", CefrLevel.A1, (short) 20),
                point((short) 2, "PAST_SIMPLE", CefrLevel.A2, (short) 10)));

        var result = service.activeGrammarPoints(null);

        assertThat(result).extracting(response -> response.code())
                .containsExactly("PRESENT_SIMPLE", "PAST_SIMPLE");
        assertThat(result.getFirst()).satisfies(response -> {
            assertThat(response.id()).isEqualTo((short) 1);
            assertThat(response.nameVi()).isEqualTo("Tên PRESENT_SIMPLE");
            assertThat(response.nameEn()).isEqualTo("Name PRESENT_SIMPLE");
            assertThat(response.cefrLevel()).isEqualTo(CefrLevel.A1);
            assertThat(response.summaryVi()).isEqualTo("Tóm tắt PRESENT_SIMPLE");
            assertThat(response.sortOrder()).isEqualTo((short) 20);
            assertThat(response.reference()).isNull();
        });
        verify(grammarPoints).findAllByIsActiveTrueOrderByCefrLevelAscSortOrderAscIdAsc();
        verifyNoMoreInteractions(grammarPoints);
    }

    @Test
    void delegatesCefrFilteringToTheRepository() {
        when(grammarPoints.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(CefrLevel.B1))
                .thenReturn(List.of(point((short) 7, "PRESENT_PERFECT", CefrLevel.B1, (short) 10)));

        var result = service.activeGrammarPoints(CefrLevel.B1);

        assertThat(result).singleElement()
                .satisfies(response -> assertThat(response.code()).isEqualTo("PRESENT_PERFECT"));
        verify(grammarPoints).findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(CefrLevel.B1);
        verifyNoMoreInteractions(grammarPoints);
    }

    @Test
    void returnsTheReferenceRowsAndNote() {
        GrammarPoint point = point((short) 3, "PRESENT_PERFECT", CefrLevel.B1, (short) 10);
        point.setReferenceSource("CEFRJ_GRAMMAR");
        point.setReferenceItems("""
                [{"id": "62", "code": "TA.PRPF.AFF", "item": "TENSE/ASPECT: PRESENT PERFECT",
                  "sentenceType": "AFF. DEC.", "cefrj": "A2.1", "coreInventory": "A2-B1", "egp": "B1-B2, C2"}]
                """);
        point.setReferenceNote("ghi chú");
        when(grammarPoints.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(CefrLevel.B1))
                .thenReturn(List.of(point));

        var reference = service.activeGrammarPoints(CefrLevel.B1).getFirst().reference();

        assertThat(reference.sourceCode()).isEqualTo("CEFRJ_GRAMMAR");
        assertThat(reference.note()).isEqualTo("ghi chú");
        assertThat(reference.items()).singleElement().satisfies(item -> {
            assertThat(item.code()).isEqualTo("TA.PRPF.AFF");
            assertThat(item.cefrj()).isEqualTo("A2.1");
            assertThat(item.coreInventory()).isEqualTo("A2-B1");
            assertThat(item.egp()).isEqualTo("B1-B2, C2");
        });
    }

    @Test
    void unreadableReferenceRowsDegradeToAnEmptyList() {
        GrammarPoint point = point((short) 4, "ARTICLES", CefrLevel.A1, (short) 40);
        point.setReferenceSource("CEFRJ_GRAMMAR");
        point.setReferenceItems("not json");
        when(grammarPoints.findAllByIsActiveTrueAndCefrLevelOrderBySortOrderAscIdAsc(CefrLevel.A1))
                .thenReturn(List.of(point));

        var reference = service.activeGrammarPoints(CefrLevel.A1).getFirst().reference();

        assertThat(reference.sourceCode()).isEqualTo("CEFRJ_GRAMMAR");
        assertThat(reference.items()).isEmpty();
    }

    private static GrammarPoint point(Short id, String code, CefrLevel cefr, Short sortOrder) {
        return GrammarPoint.builder()
                .id(id)
                .code(code)
                .nameVi("Tên " + code)
                .nameEn("Name " + code)
                .cefrLevel(cefr)
                .summaryVi("Tóm tắt " + code)
                .sortOrder(sortOrder)
                .isActive(true)
                .build();
    }
}
