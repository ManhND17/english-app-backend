package com.example.english_app.service.vocabulary.importing;

import com.example.english_app.config.VocabularyContentProperties;
import com.example.english_app.entity.content.ContentSource;
import com.example.english_app.entity.enums.VocabularyImportItemStatus;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.VocabularyImportItem;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.content.ContentSourceRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyImportBatchRepository;
import com.example.english_app.repository.vocabulary.VocabularyImportItemRepository;
import com.example.english_app.service.user.ContentAuthorAccess;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VocabularyImportServiceTest {

    private static final jakarta.validation.ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    private final TopicRepository topicRepository = mock(TopicRepository.class);
    private final ContentSourceRepository contentSourceRepository = mock(ContentSourceRepository.class);
    private final VocabularyContentProperties properties = new VocabularyContentProperties();
    private final Validator validator = FACTORY.getValidator();
    private final VocabularyImportService service = new VocabularyImportService(
            mock(VocabularyImportBatchRepository.class), mock(VocabularyImportItemRepository.class), topicRepository,
            contentSourceRepository, mock(VocabularyImportProcessor.class), mock(ContentAuthorAccess.class), properties,
            new ObjectMapper(), validator, mock(TransactionTemplate.class));

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @BeforeEach
    void setUp() {
        when(topicRepository.findAllById(anyCollection())).thenReturn(List.of(Topic.builder().id((short) 3).build()));
        ContentSource cefrJ = new ContentSource();
        cefrJ.setCode("CEFR_J");
        when(contentSourceRepository.findAll()).thenReturn(List.of(cefrJ));
    }

    @Test
    void validRowWaitsForProcessing() {
        List<VocabularyImportItem> items = items(row("abandon", 3, "\"attribution\":{\"cefrLevel\":\"CEFR_J\"}"));

        assertThat(items).singleElement().satisfies(item -> {
            assertThat(item.getStatus()).isEqualTo(VocabularyImportItemStatus.PENDING);
            assertThat(item.getWord()).isEqualTo("abandon");
            assertThat(item.getPayload()).contains("abandon");
            assertThat(item.getLineNo()).isEqualTo(1);
        });
    }

    @Test
    void lineThatIsNotJsonIsInvalidButDoesNotStopTheFile() {
        List<VocabularyImportItem> items = items("not json", row("abandon", 3, null));

        assertThat(items).extracting(VocabularyImportItem::getStatus)
                .containsExactly(VocabularyImportItemStatus.INVALID, VocabularyImportItemStatus.PENDING);
        assertThat(items.get(0).getWord()).isEqualTo("(dòng 1)");
        assertThat(items.get(0).getProcessedAt()).isNotNull();
    }

    @Test
    void rowMissingRequiredFieldsIsInvalidWithTheReason() {
        List<VocabularyImportItem> items = items(
                "{\"word\":\"abandon\",\"cefrLevel\":\"B1\",\"topicId\":3,\"exampleSentences\":[{\"sentence\":\"x\"}]}");

        assertThat(items.get(0).getStatus()).isEqualTo(VocabularyImportItemStatus.INVALID);
        assertThat(items.get(0).getError()).contains("Thiếu nghĩa tiếng Việt", "Thiếu phiên âm IPA");
    }

    @Test
    void unknownTopicIsInvalid() {
        List<VocabularyImportItem> items = items(row("abandon", 99, null));

        assertThat(items.get(0).getStatus()).isEqualTo(VocabularyImportItemStatus.INVALID);
        assertThat(items.get(0).getError()).isEqualTo("Chủ đề 99 không tồn tại");
    }

    @Test
    void attributionMustNameAKnownSource() {
        List<VocabularyImportItem> items = items(row("abandon", 3, "\"attribution\":{\"definitionVi\":\"SKYPEDIA\"}"));

        assertThat(items.get(0).getStatus()).isEqualTo(VocabularyImportItemStatus.INVALID);
        assertThat(items.get(0).getError()).contains("SKYPEDIA");
    }

    @Test
    void unknownQualityFlagMakesTheLineInvalid() {
        List<VocabularyImportItem> items = items(row("abandon", 3, "\"qualityFlags\":[\"NOT_A_FLAG\"]"));

        assertThat(items.get(0).getStatus()).isEqualTo(VocabularyImportItemStatus.INVALID);
    }

    @Test
    void duplicateWordInTheFileIsSkippedCaseInsensitively() {
        List<VocabularyImportItem> items = items(row("Abandon", 3, null), row("abandon", 3, null));

        assertThat(items.get(1).getStatus()).isEqualTo(VocabularyImportItemStatus.SKIPPED);
        assertThat(items.get(1).getError()).isEqualTo("Trùng với dòng 1");
    }

    @Test
    void blankLinesAreIgnoredAndLineNumbersFollowTheFile() {
        var lines = service.readLines(file("﻿" + row("a", 3, null) + "\n\n" + row("b", 3, null) + "\r\n"));

        assertThat(lines).extracting(VocabularyImportService.Line::number).containsExactly(1, 3);
    }

    @Test
    void emptyFileIsRejected() {
        AppException error = assertThrows(AppException.class, () -> service.readLines(file("\n  \n")));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_IMPORT_FILE_INVALID);
    }

    @Test
    void fileOverTheRowLimitIsRejected() {
        properties.getImporting().setMaxRows(1);

        AppException error = assertThrows(AppException.class,
                () -> service.readLines(file(row("a", 3, null) + "\n" + row("b", 3, null))));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_IMPORT_TOO_LARGE);
    }

    @Test
    void fileThatIsNotUtf8IsRejected() {
        MockMultipartFile latin1 = new MockMultipartFile("file", "words.jsonl", "application/x-ndjson",
                new byte[] {(byte) 0xC3, (byte) 0x28});

        AppException error = assertThrows(AppException.class, () -> service.readLines(latin1));

        assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VOCABULARY_IMPORT_FILE_INVALID);
    }

    private List<VocabularyImportItem> items(String... lines) {
        return service.toItems(service.readLines(file(String.join("\n", lines))));
    }

    private static MockMultipartFile file(String content) {
        return new MockMultipartFile("file", "words.jsonl", "application/x-ndjson",
                content.getBytes(StandardCharsets.UTF_8));
    }

    private static String row(String word, int topicId, String extra) {
        return "{\"word\":\"" + word + "\",\"partOfSpeech\":\"verb\",\"cefrLevel\":\"B1\",\"ipaTranscription\":\"/əˈbændən/\","
                + "\"definitionVi\":\"từ bỏ\",\"topicId\":" + topicId + ","
                + "\"exampleSentences\":[{\"sentence\":\"They " + word + " the car.\",\"translationVi\":\"Họ bỏ xe.\"}]"
                + (extra == null ? "" : "," + extra) + "}";
    }
}
