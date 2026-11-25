package com.example.english_app.service.tutor;

import com.example.english_app.entity.enums.TutorFileType;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTableCell;
import org.apache.poi.xslf.usermodel.XSLFTableRow;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.springframework.stereotype.Component;

/**
 * Text of a document split into the units a citation points at: PDF pages, PPTX slides, XLSX sheets; DOCX and TXT
 * have no pages, so their text is grouped into page-sized parts.
 */
@Component
public class TextExtractor {

    static final int PAGE_CHARS = 3000;
    private static final Pattern PAGE_MARK = Pattern.compile("\\[\\[page (\\d+)]]\\n?");

    public record Page(int number, String text) {
    }

    public record Extracted(List<Page> pages, boolean truncated) {

        public int chars() {
            return pages.stream().mapToInt(page -> page.text().length()).sum();
        }

        /** Whole text with a [[page n]] marker before each unit, kept for summaries. */
        public String marked() {
            StringBuilder text = new StringBuilder();
            for (Page page : pages) {
                text.append("[[page ").append(page.number()).append("]]\n").append(page.text()).append("\n\n");
            }
            return text.toString();
        }
    }

    /** The pages of a text written by {@link Extracted#marked()}. */
    public static List<Page> pagesOf(String marked) {
        List<Page> pages = new ArrayList<>();
        Matcher matcher = PAGE_MARK.matcher(marked);
        int number = -1;
        int textStart = 0;
        while (matcher.find()) {
            if (number >= 0) {
                pages.add(new Page(number, marked.substring(textStart, matcher.start()).strip()));
            }
            number = Integer.parseInt(matcher.group(1));
            textStart = matcher.end();
        }
        if (number >= 0) {
            pages.add(new Page(number, marked.substring(textStart).strip()));
        } else if (!marked.isBlank()) {
            pages.add(new Page(1, marked.strip()));
        }
        return pages;
    }

    public Extracted extract(TutorFileType type, byte[] bytes, int maxPages, int maxChars) throws IOException {
        Limits limits = new Limits(maxPages, maxChars);
        switch (type) {
            case PDF -> pdf(bytes, limits);
            case DOCX -> docx(bytes, limits);
            case PPTX -> pptx(bytes, limits);
            case XLSX -> xlsx(bytes, limits);
            case TXT -> grouped(List.of(new String(bytes, StandardCharsets.UTF_8)), limits);
        }
        return new Extracted(limits.pages, limits.truncated);
    }

    private static void pdf(byte[] bytes, Limits limits) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            int total = document.getNumberOfPages();
            for (int number = 1; number <= total && limits.open(); number++) {
                stripper.setStartPage(number);
                stripper.setEndPage(number);
                limits.add(number, stripper.getText(document));
            }
            if (total > limits.pages.size()) {
                limits.truncated = true;
            }
        }
    }

    private static void docx(byte[] bytes, Limits limits) throws IOException {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            List<String> blocks = new ArrayList<>();
            for (IBodyElement element : document.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    blocks.add(paragraph.getText());
                } else if (element instanceof XWPFTable table) {
                    table.getRows().forEach(row -> blocks.add(String.join(" | ",
                            row.getTableCells().stream().map(cell -> cell.getText().strip()).toList())));
                }
            }
            grouped(blocks, limits);
        }
    }

    private static void pptx(byte[] bytes, Limits limits) throws IOException {
        try (XMLSlideShow show = new XMLSlideShow(new ByteArrayInputStream(bytes))) {
            List<XSLFSlide> slides = show.getSlides();
            for (int i = 0; i < slides.size() && limits.open(); i++) {
                StringBuilder text = new StringBuilder();
                for (XSLFShape shape : slides.get(i).getShapes()) {
                    if (shape instanceof XSLFTextShape textShape) {
                        text.append(textShape.getText()).append('\n');
                    } else if (shape instanceof XSLFTable table) {
                        for (XSLFTableRow row : table.getRows()) {
                            text.append(String.join(" | ",
                                    row.getCells().stream().map(XSLFTableCell::getText).toList())).append('\n');
                        }
                    }
                }
                limits.add(i + 1, text.toString());
            }
            if (slides.size() > limits.pages.size()) {
                limits.truncated = true;
            }
        }
    }

    private static void xlsx(byte[] bytes, Limits limits) throws IOException {
        DataFormatter formatter = new DataFormatter();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            int sheets = workbook.getNumberOfSheets();
            for (int i = 0; i < sheets && limits.open(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                StringBuilder text = new StringBuilder(sheet.getSheetName()).append('\n');
                for (Row row : sheet) {
                    List<String> cells = new ArrayList<>();
                    for (Cell cell : row) {
                        String value = formatter.formatCellValue(cell).strip();
                        if (!value.isEmpty()) {
                            cells.add(value);
                        }
                    }
                    if (!cells.isEmpty()) {
                        text.append(String.join(" | ", cells)).append('\n');
                    }
                    if (text.length() > limits.maxChars) {
                        break;
                    }
                }
                limits.add(i + 1, text.toString());
            }
            if (sheets > limits.pages.size()) {
                limits.truncated = true;
            }
        }
    }

    /** Packs blocks of a page-less document into parts of about {@link #PAGE_CHARS} characters. */
    private static void grouped(List<String> blocks, Limits limits) {
        StringBuilder part = new StringBuilder();
        int number = 1;
        for (String block : blocks) {
            for (String piece : split(block.strip(), PAGE_CHARS)) {
                if (!part.isEmpty() && part.length() + piece.length() > PAGE_CHARS) {
                    if (!limits.open()) {
                        return;
                    }
                    limits.add(number++, part.toString());
                    part.setLength(0);
                }
                if (!piece.isEmpty()) {
                    part.append(piece).append('\n');
                }
            }
        }
        if (!part.isEmpty() && limits.open()) {
            limits.add(number, part.toString());
        }
    }

    private static List<String> split(String text, int size) {
        List<String> pieces = new ArrayList<>();
        for (int from = 0; from < text.length(); from += size) {
            pieces.add(text.substring(from, Math.min(text.length(), from + size)));
        }
        if (pieces.isEmpty()) {
            pieces.add("");
        }
        return pieces;
    }

    private static final class Limits {
        private final int maxPages;
        private final int maxChars;
        private final List<Page> pages = new ArrayList<>();
        private int chars;
        private boolean truncated;

        private Limits(int maxPages, int maxChars) {
            this.maxPages = maxPages;
            this.maxChars = maxChars;
        }

        private boolean open() {
            if (pages.size() >= maxPages || chars >= maxChars) {
                truncated = true;
                return false;
            }
            return true;
        }

        private void add(int number, String raw) {
            String text = raw == null ? "" : raw.replace("\u0000", "").replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                    .replaceAll("\\n\\s*\\n+", "\n").strip();
            if (chars + text.length() > maxChars) {
                text = text.substring(0, maxChars - chars);
                truncated = true;
            }
            chars += text.length();
            pages.add(new Page(number, text));
        }
    }
}
