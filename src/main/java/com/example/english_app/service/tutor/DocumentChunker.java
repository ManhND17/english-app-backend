package com.example.english_app.service.tutor;

import com.example.english_app.service.tutor.TextExtractor.Page;
import java.util.ArrayList;
import java.util.List;

/**
 * Splits page text into overlapping chunks for embedding. Chunks prefer to end at a page or paragraph boundary and
 * remember the pages they cover, so a citation can name them.
 */
final class DocumentChunker {

    record Piece(int pageFrom, int pageTo, String text) {
    }

    private record Unit(int page, String text) {
    }

    private DocumentChunker() {
    }

    static List<Piece> chunk(List<Page> pages, int chunkChars, int overlapChars) {
        List<Unit> units = new ArrayList<>();
        for (Page page : pages) {
            for (String part : splitPage(page.text(), chunkChars)) {
                units.add(new Unit(page.number(), part));
            }
        }
        List<Piece> pieces = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int from = -1;
        int to = -1;
        for (Unit unit : units) {
            if (!text.isEmpty() && text.length() + unit.text().length() + 1 > chunkChars) {
                pieces.add(new Piece(from, to, text.toString().strip()));
                String tail = tail(text.toString(), overlapChars);
                text.setLength(0);
                text.append(tail);
                from = tail.isEmpty() ? unit.page() : to;
            }
            if (from < 0) {
                from = unit.page();
            }
            text.append(unit.text()).append('\n');
            to = unit.page();
        }
        if (!text.toString().isBlank()) {
            pieces.add(new Piece(from, to, text.toString().strip()));
        }
        return pieces;
    }

    /** Parts of one page no longer than {@code max}, cut after a paragraph, a sentence or a space when possible. */
    static List<String> splitPage(String text, int max) {
        List<String> parts = new ArrayList<>();
        String rest = text.strip();
        while (rest.length() > max) {
            int cut = lastBreak(rest, max);
            parts.add(rest.substring(0, cut).strip());
            rest = rest.substring(cut).strip();
        }
        if (!rest.isEmpty()) {
            parts.add(rest);
        }
        return parts;
    }

    private static int lastBreak(String text, int max) {
        int minimum = max / 2;
        for (String separator : List.of("\n", ". ", "? ", "! ", " ")) {
            int index = text.lastIndexOf(separator, max - separator.length());
            if (index >= minimum) {
                return index + separator.length();
            }
        }
        return max;
    }

    /** The last {@code chars} characters, starting at a word so the overlap does not begin mid-word. */
    private static String tail(String text, int chars) {
        if (chars <= 0 || text.length() <= chars) {
            return chars <= 0 ? "" : text;
        }
        String tail = text.substring(text.length() - chars);
        int space = tail.indexOf(' ');
        return space >= 0 && space < tail.length() - 1 ? tail.substring(space + 1) : tail;
    }
}
