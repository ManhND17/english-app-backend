package com.example.english_app.service.tutor;

import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.service.tutor.TextExtractor.Extracted;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class TextExtractorTest {

    private final TextExtractor extractor = new TextExtractor();

    @Test
    void pdfTextKeepsItsPageNumbers() throws IOException {
        Extracted extracted = extractor.extract(TutorFileType.PDF, pdf("Present perfect", "Past simple", null),
                300, 400_000);

        assertThat(extracted.pages()).extracting(TextExtractor.Page::number).containsExactly(1, 2, 3);
        assertThat(extracted.pages().get(1).text()).contains("Past simple");
        assertThat(extracted.marked()).contains("[[page 2]]\nPast simple");
    }

    @Test
    void storedTextGivesBackItsPages() throws IOException {
        Extracted extracted = extractor.extract(TutorFileType.PDF, pdf("Present perfect", "Past simple"), 300, 400_000);

        assertThat(TextExtractor.pagesOf(extracted.marked())).isEqualTo(extracted.pages());
        assertThat(TextExtractor.pagesOf("plain notes")).extracting(TextExtractor.Page::number).containsExactly(1);
    }

    @Test
    void aPdfWithoutTextHasNoLetters() throws IOException {
        Extracted extracted = extractor.extract(TutorFileType.PDF, pdf(null, null, null), 300, 400_000);

        assertThat(DocumentProcessor.letters(extracted)).isZero();
    }

    @Test
    void pagesBeyondTheLimitAreDroppedAndReported() throws IOException {
        Extracted extracted = extractor.extract(TutorFileType.PDF, pdf("One", "Two", "Three"), 2, 400_000);

        assertThat(extracted.pages()).hasSize(2);
        assertThat(extracted.truncated()).isTrue();
    }

    @Test
    void slidesAreNumberedInOrder() throws IOException {
        XMLSlideShow show = new XMLSlideShow();
        for (String text : new String[] {"Unit 3", "Conditionals type 1"}) {
            XSLFTextBox box = show.createSlide().createTextBox();
            box.setText(text);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        show.write(out);
        show.close();

        Extracted extracted = extractor.extract(TutorFileType.PPTX, out.toByteArray(), 300, 400_000);

        assertThat(extracted.pages()).extracting(TextExtractor.Page::text).containsExactly("Unit 3",
                "Conditionals type 1");
    }

    @Test
    void wordParagraphsAndSheetsAreRead() throws IOException {
        XWPFDocument document = new XWPFDocument();
        document.createParagraph().createRun().setText("Relative clauses use who, which, that.");
        ByteArrayOutputStream word = new ByteArrayOutputStream();
        document.write(word);
        document.close();
        XSSFWorkbook workbook = new XSSFWorkbook();
        workbook.createSheet("Words").createRow(0).createCell(0).setCellValue("routine");
        ByteArrayOutputStream sheet = new ByteArrayOutputStream();
        workbook.write(sheet);
        workbook.close();

        assertThat(extractor.extract(TutorFileType.DOCX, word.toByteArray(), 300, 400_000).marked())
                .contains("[[page 1]]", "Relative clauses");
        assertThat(extractor.extract(TutorFileType.XLSX, sheet.toByteArray(), 300, 400_000).pages().getFirst()
                .text()).contains("Words", "routine");
    }

    @Test
    void plainTextIsGroupedIntoPages() throws IOException {
        byte[] text = "Line of notes about articles.\n".repeat(400).getBytes(StandardCharsets.UTF_8);

        Extracted extracted = extractor.extract(TutorFileType.TXT, text, 300, 400_000);

        assertThat(extracted.pages().size()).isGreaterThan(3);
        assertThat(extracted.pages()).allSatisfy(page ->
                assertThat(page.text().length()).isLessThanOrEqualTo(TextExtractor.PAGE_CHARS + 1));
    }

    private static byte[] pdf(String... pageTexts) throws IOException {
        try (PDDocument document = new PDDocument()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                document.addPage(page);
                if (text != null) {
                    try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                        stream.beginText();
                        stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                        stream.newLineAtOffset(72, 700);
                        stream.showText(text);
                        stream.endText();
                    }
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }
}
