package com.example.english_app.service.practice;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.repository.practice.GrammarPointRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class GrammarPointServiceTest {

    private final GrammarPointRepository grammarPoints = mock(GrammarPointRepository.class);
    private final GrammarPointService service = new GrammarPointService(grammarPoints);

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
