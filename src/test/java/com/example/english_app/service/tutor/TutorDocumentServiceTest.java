package com.example.english_app.service.tutor;

import com.example.english_app.entity.enums.FileType;
import com.example.english_app.entity.enums.TutorFileType;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TutorDocumentServiceTest {

    @Test
    void attachmentsAreRecognisedByTheirContent() {
        assertThat(TutorDocumentService.attachmentType("bai.pdf", bytes("%PDF-1.7 ..."))).isEqualTo(TutorFileType.PDF);
        assertThat(TutorDocumentService.attachmentType("notes", bytes("%PDF-1.4"))).isEqualTo(TutorFileType.PDF);
        assertThat(TutorDocumentService.attachmentType("Unit.docx", bytes("PK\u0003\u0004..")))
                .isEqualTo(TutorFileType.DOCX);
        assertThat(TutorDocumentService.attachmentType("slides.PPTX", bytes("PK\u0003\u0004..")))
                .isEqualTo(TutorFileType.PPTX);
        assertThat(TutorDocumentService.attachmentType("ghi chú.txt", "Thì hiện tại".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo(TutorFileType.TXT);
    }

    @Test
    void aRenamedExecutableOrBinaryIsRejected() {
        for (Object[] file : new Object[][] {
                {"virus.pdf", bytes("MZ\u0090\u0000")},
                {"sheet.xlsx", bytes("PK\u0003\u0004..")},
                {"data.txt", new byte[] {'a', 0, 'b'}},
                {"image.txt", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}}}) {
            assertThatThrownBy(() -> TutorDocumentService.attachmentType((String) file[0], (byte[]) file[1]))
                    .as((String) file[0])
                    .isInstanceOf(AppException.class)
                    .extracting(e -> ((AppException) e).getErrorCode()).isEqualTo(ErrorCode.TUTOR_FILE_NOT_SUPPORTED);
        }
    }

    @Test
    void onlyTextDocumentsOfCoursesAreRead() {
        assertThat(TutorDocumentService.readableType(FileType.XLSX)).isEqualTo(TutorFileType.XLSX);
        assertThat(TutorDocumentService.readableType(FileType.MP4)).isNull();
        assertThat(TutorDocumentService.readableType(FileType.OTHER)).isNull();
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }
}
