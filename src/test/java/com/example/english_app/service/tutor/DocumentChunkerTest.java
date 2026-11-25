package com.example.english_app.service.tutor;

import com.example.english_app.service.tutor.DocumentChunker.Piece;
import com.example.english_app.service.tutor.TextExtractor.Page;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentChunkerTest {

    @Test
    void shortPagesShareAChunkAndKeepTheirPageRange() {
        List<Piece> pieces = DocumentChunker.chunk(List.of(new Page(1, "Slide one."), new Page(2, "Slide two.")),
                2800, 400);

        assertThat(pieces).singleElement().satisfies(piece -> {
            assertThat(piece.pageFrom()).isEqualTo(1);
            assertThat(piece.pageTo()).isEqualTo(2);
            assertThat(piece.text()).contains("Slide one.", "Slide two.");
        });
    }

    @Test
    void longDocumentsAreSplitWithinTheSizeLimitAndOverlap() {
        List<Page> pages = new ArrayList<>();
        for (int number = 1; number <= 6; number++) {
            pages.add(new Page(number, ("Page " + number + " sentence about grammar. ").repeat(60)));
        }

        List<Piece> pieces = DocumentChunker.chunk(pages, 2800, 400);

        assertThat(pieces.size()).isGreaterThan(3);
        assertThat(pieces).allSatisfy(piece -> assertThat(piece.text().length()).isLessThanOrEqualTo(3300));
        assertThat(pieces.getFirst().pageFrom()).isEqualTo(1);
        assertThat(pieces.getLast().pageTo()).isEqualTo(6);
        String endOfFirst = pieces.get(0).text().substring(pieces.get(0).text().length() - 100);
        assertThat(pieces.get(1).text()).contains(endOfFirst.substring(endOfFirst.indexOf(' ') + 1));
    }

    @Test
    void aPageLongerThanAChunkIsCutAtASentence() {
        List<String> parts = DocumentChunker.splitPage("First sentence is here. ".repeat(200), 1000);

        assertThat(parts).allSatisfy(part -> {
            assertThat(part.length()).isLessThanOrEqualTo(1000);
            assertThat(part).endsWith(".");
        });
    }
}
