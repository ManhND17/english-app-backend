package com.example.english_app.service.classroom;

import org.springframework.context.ApplicationEventPublisher;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.TeachingMaterial;
import com.example.english_app.entity.enums.FileType;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.storage.FileContentValidator;
import com.example.english_app.service.storage.StoredFileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.Optional;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TeachingMaterialServiceTest {
    private static final byte[] PDF_BYTES = "%PDF-1.7\n%%EOF".getBytes();

    @Mock private CourseRepository courseRepository;
    @Mock private CloudinaryService cloudinaryService;
    @Mock private UserRepository userRepository;
    @Mock private ClassroomMapper classroomMapper;
    @Mock private TeachingMaterialRepository teachingMaterialRepository;
    @Mock private com.example.english_app.repository.classroom.SyllabusItemRepository syllabusItemRepository;
    @Mock private CourseAccessService courseAccessService;
    @Mock private StoredFileStore storedFileStore;
    @Mock private FileContentValidator contentValidator;
    @org.mockito.Mock private com.example.english_app.service.notification.AnnouncementService announcementService;
    @Mock private ApplicationEventPublisher events;
    @InjectMocks private TeachingMaterialService service;

    @Test
    void unreachableStorageHostReturnsMappedErrorInsteadOf500() {
        Course course = Course.builder().id(10L).build();
        // ".invalid" is reserved (RFC 2606) and never resolves, like the seeded cdn.example.com links.
        TeachingMaterial material = TeachingMaterial.builder().id(1L).course(course).title("Slides")
                .fileType(FileType.PDF).fileUrl("https://materials.example.invalid/slides.pdf").build();
        when(teachingMaterialRepository.findById(1L)).thenReturn(Optional.of(material));

        AppException error = assertThrows(AppException.class, () -> service.getMaterialContent(5L, 10L, 1L));

        assertEquals(ErrorCode.MATERIAL_CONTENT_UNAVAILABLE, error.getErrorCode());
        verify(courseAccessService).requireCourseViewer(5L, course);
    }

    @Test
    void malformedStoredUrlReturnsMappedError() {
        Course course = Course.builder().id(10L).build();
        TeachingMaterial material = TeachingMaterial.builder().id(2L).course(course).title("Broken")
                .fileType(FileType.PDF).fileUrl("not a url").build();
        when(teachingMaterialRepository.findById(2L)).thenReturn(Optional.of(material));

        AppException error = assertThrows(AppException.class, () -> service.getMaterialContent(5L, 10L, 2L));

        assertEquals(ErrorCode.MATERIAL_CONTENT_UNAVAILABLE, error.getErrorCode());
    }

    @Test
    void replaceFileSwapsStoredFileAndQueuesOldForCleanup() throws Exception {
        Course course = Course.builder().id(10L).build();
        TeachingMaterial material = TeachingMaterial.builder().id(3L).course(course).title("Old slides")
                .fileType(FileType.PDF).fileUrl("https://cdn.test/old.pdf")
                .cloudinaryPublicId("materials/old").cloudinaryResourceType("image").fileSizeKb(10).build();
        when(teachingMaterialRepository.findById(3L)).thenReturn(Optional.of(material));
        // New PDFs are stored as raw files, whose public delivery Cloudinary does not block.
        when(cloudinaryService.uploadWithMetadata(any(), eq("raw"), eq("materials"), eq("new.pdf")))
                .thenReturn(new CloudinaryService.UploadedFile("https://cdn.test/new.pdf", "materials/new", "raw"));
        when(teachingMaterialRepository.save(any(TeachingMaterial.class))).thenAnswer(invocation -> invocation.getArgument(0));
        MockMultipartFile file = new MockMultipartFile("file", "new.pdf", "application/pdf", PDF_BYTES);

        service.replaceMaterialFile(3L, 5L, 10L, file, "  New slides ");

        verify(courseAccessService).requireOwnerOrAdmin(5L, course, null);
        assertEquals("https://cdn.test/new.pdf", material.getFileUrl());
        assertEquals("materials/new", material.getCloudinaryPublicId());
        assertEquals("New slides", material.getTitle());
        verify(storedFileStore).queueMaterialDeletion(3L, "https://cdn.test/old.pdf", "materials/old", "image");
    }

    @Test
    void pdfBlockedByCloudinaryIsFetchedThroughTheSignedDownloadLink() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/public", exchange -> {
            exchange.sendResponseHeaders(401, -1);
            exchange.close();
        });
        server.createContext("/signed", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/pdf");
            exchange.sendResponseHeaders(200, PDF_BYTES.length);
            exchange.getResponseBody().write(PDF_BYTES);
            exchange.close();
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            Course course = Course.builder().id(10L).build();
            TeachingMaterial material = TeachingMaterial.builder().id(4L).course(course).title("Slides")
                    .fileType(FileType.PDF).fileUrl(base + "/public")
                    .cloudinaryPublicId("materials_abc").cloudinaryResourceType("image").build();
            when(teachingMaterialRepository.findById(4L)).thenReturn(Optional.of(material));
            when(cloudinaryService.signedDownloadUrl("materials_abc", "image", "pdf")).thenReturn(base + "/signed");

            var content = service.getMaterialContent(5L, 10L, 4L);

            assertArrayEquals(PDF_BYTES, content.bytes());
            assertEquals("application/pdf", content.contentType());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rawPdfBlockedByCloudinaryIsFetchedThroughTheSignedDownloadLink() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/public", exchange -> {
            exchange.sendResponseHeaders(401, -1);
            exchange.close();
        });
        server.createContext("/signed", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/pdf");
            exchange.sendResponseHeaders(200, PDF_BYTES.length);
            exchange.getResponseBody().write(PDF_BYTES);
            exchange.close();
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            Course course = Course.builder().id(10L).build();
            TeachingMaterial material = TeachingMaterial.builder().id(6L).course(course).title("Notes")
                    .fileType(FileType.PDF).fileUrl(base + "/public")
                    .cloudinaryPublicId("materials_x.pdf").cloudinaryResourceType("raw").build();
            when(teachingMaterialRepository.findById(6L)).thenReturn(Optional.of(material));
            when(cloudinaryService.signedDownloadUrl("materials_x.pdf", "raw", "pdf")).thenReturn(base + "/signed");

            var content = service.getMaterialContent(5L, 10L, 6L);

            assertArrayEquals(PDF_BYTES, content.bytes());
            assertEquals("application/pdf", content.contentType());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void aFileWithoutACloudinaryIdIsNotRetriedWithASignedLink() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/gone", exchange -> {
            exchange.sendResponseHeaders(404, -1);
            exchange.close();
        });
        server.start();
        try {
            Course course = Course.builder().id(10L).build();
            TeachingMaterial material = TeachingMaterial.builder().id(7L).course(course).title("Notes")
                    .fileType(FileType.DOCX).fileUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/gone")
                    .build();
            when(teachingMaterialRepository.findById(7L)).thenReturn(Optional.of(material));

            AppException error = assertThrows(AppException.class, () -> service.getMaterialContent(5L, 10L, 7L));

            assertEquals(ErrorCode.MATERIAL_CONTENT_UNAVAILABLE, error.getErrorCode());
            verify(cloudinaryService, never()).signedDownloadUrl(any(), any(), any());
        } finally {
            server.stop(0);
        }
    }

    private TeachingMaterial existingMaterial() {
        TeachingMaterial material = TeachingMaterial.builder().id(3L).course(Course.builder().id(10L).build())
                .title("Old").fileType(FileType.PDF).fileUrl("https://cdn.test/old.pdf")
                .cloudinaryPublicId("materials/old").cloudinaryResourceType("raw").fileSizeKb(10).build();
        when(teachingMaterialRepository.findById(3L)).thenReturn(Optional.of(material));
        return material;
    }

    @Test
    void pptxSentAsGenericBinaryIsRecognisedByItsExtension() throws Exception {
        TeachingMaterial material = existingMaterial();
        when(cloudinaryService.uploadWithMetadata(any(), eq("raw"), eq("materials"), eq("slides.pptx")))
                .thenReturn(new CloudinaryService.UploadedFile("https://cdn.test/slides.pptx", "materials/s.pptx", "raw"));
        when(teachingMaterialRepository.save(any(TeachingMaterial.class))).thenAnswer(invocation -> invocation.getArgument(0));
        // A PC without Office sends .pptx as application/octet-stream.
        MockMultipartFile file = new MockMultipartFile("file", "slides.pptx", "application/octet-stream", PDF_BYTES);

        service.replaceMaterialFile(3L, 5L, 10L, file, null);

        verify(contentValidator).validate(any(byte[].class),
                eq("application/vnd.openxmlformats-officedocument.presentationml.presentation"));
        assertEquals(FileType.PPTX, material.getFileType());
    }

    @Test
    void excelWorkbookIsAccepted() throws Exception {
        TeachingMaterial material = existingMaterial();
        when(cloudinaryService.uploadWithMetadata(any(), eq("raw"), eq("materials"), eq("scores.xlsx")))
                .thenReturn(new CloudinaryService.UploadedFile("https://cdn.test/scores.xlsx", "materials/x.xlsx", "raw"));
        when(teachingMaterialRepository.save(any(TeachingMaterial.class))).thenAnswer(invocation -> invocation.getArgument(0));
        MockMultipartFile file = new MockMultipartFile("file", "scores.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", PDF_BYTES);

        service.replaceMaterialFile(3L, 5L, 10L, file, null);

        assertEquals(FileType.XLSX, material.getFileType());
    }

    @Test
    void unsupportedOrOversizedFilesGetAClearMessage() {
        existingMaterial();
        MockMultipartFile legacyExcel = new MockMultipartFile("file", "scores.xls", "application/vnd.ms-excel", PDF_BYTES);
        AppException unsupported = assertThrows(AppException.class,
                () -> service.replaceMaterialFile(3L, 5L, 10L, legacyExcel, null));
        assertTrue(unsupported.getMessage().contains("Excel (.xlsx)"));

        MockMultipartFile huge = new MockMultipartFile("file", "big.pptx", "application/octet-stream",
                new byte[10 * 1024 * 1024 + 1]);
        AppException tooBig = assertThrows(AppException.class, () -> service.replaceMaterialFile(3L, 5L, 10L, huge, null));
        assertTrue(tooBig.getMessage().contains("10 MB"));
        verifyNoInteractions(cloudinaryService);
    }

    @Test
    void fileWhoseContentDoesNotMatchItsTypeIsRejected() {
        existingMaterial();
        doThrow(ErrorCode.INVALID_REQUEST.toException()).when(contentValidator).validate(any(byte[].class), any());
        MockMultipartFile fake = new MockMultipartFile("file", "virus.pptx", "application/octet-stream", PDF_BYTES);

        AppException error = assertThrows(AppException.class, () -> service.replaceMaterialFile(3L, 5L, 10L, fake, null));

        assertTrue(error.getMessage().contains("không đúng định dạng"));
        verifyNoInteractions(cloudinaryService);
    }

    @Test
    void replaceFileRejectsMaterialFromAnotherCourse() {
        TeachingMaterial material = TeachingMaterial.builder().id(3L).course(Course.builder().id(99L).build()).build();
        when(teachingMaterialRepository.findById(3L)).thenReturn(Optional.of(material));
        MockMultipartFile file = new MockMultipartFile("file", "new.pdf", "application/pdf", PDF_BYTES);

        AppException error = assertThrows(AppException.class, () -> service.replaceMaterialFile(3L, 5L, 10L, file, null));

        assertEquals(ErrorCode.MATERIAL_NOT_FOUND, error.getErrorCode());
        verifyNoInteractions(cloudinaryService, storedFileStore);
    }
}
