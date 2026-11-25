package com.example.english_app.service.classroom;

import com.example.english_app.service.tutor.TutorDocumentService;
import java.util.HashMap;
import org.springframework.beans.factory.ObjectProvider;
import com.example.english_app.event.TeachingMaterialChangedEvent;
import com.example.english_app.event.TeachingMaterialChangedEvent.Change;
import org.springframework.context.ApplicationEventPublisher;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.example.english_app.dto.response.classroom.TeachingMaterialResponse;
import com.example.english_app.entity.classroom.Course;
import com.example.english_app.entity.classroom.TeachingMaterial;
import com.example.english_app.entity.enums.FileType;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.mapper.ClassroomMapper;
import com.example.english_app.repository.classroom.CourseRepository;
import com.example.english_app.repository.classroom.SyllabusItemRepository;
import com.example.english_app.repository.classroom.TeachingMaterialRepository;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.integration.CloudinaryService.UploadedFile;
import com.example.english_app.service.storage.StoredFileStore;
import com.example.english_app.service.storage.FileContentValidator;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.example.english_app.entity.enums.NotificationType;
import com.example.english_app.service.notification.AnnouncementService;
import com.example.english_app.service.notification.NotificationOutboxService;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TeachingMaterialService {
    private final CourseRepository courseRepository;
    private final CloudinaryService cloudinaryService;
    private final UserRepository userRepository;
    private final ClassroomMapper classroomMapper;
    private final TeachingMaterialRepository teachingMaterialRepository;
    private final SyllabusItemRepository syllabusItemRepository;
    private final CourseAccessService courseAccessService;
    private final StoredFileStore storedFileStore;
    private final FileContentValidator contentValidator;
    private final AnnouncementService announcementService;
    private final ApplicationEventPublisher events;
    // Looked up on use: the tutor reads materials through this service, so a direct reference would be circular.
    private final ObjectProvider<TutorDocumentService> tutorDocuments;

    /** Cloudinary's free plan limit for raw files (Word, PowerPoint, Excel, PDF). */
    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    /** Used when the browser sends no type or a generic one, e.g. for Office files on a PC without Office. */
    private static final Map<String, String> CONTENT_TYPE_BY_EXTENSION = Map.of(
            "pdf", "application/pdf",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "xlsx", XLSX,
            "mp4", "video/mp4",
            "mp3", "audio/mpeg",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp");
    private static final Duration CONTENT_REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            XLSX,
            "video/mp4",
            "audio/mpeg",
            "audio/mp3",
            "image/jpeg",
            "image/png",
            "image/webp");

    @Transactional
    public TeachingMaterialResponse uploadAndCreateMaterial(Long teacherId, Long courseId, MultipartFile file,
            String title) {
        User teacher = userRepository.findById(teacherId)
                .orElseThrow(() -> ErrorCode.USER_NOT_FOUND.toException());

        Course course = null;
        if (courseId != null) {
            course = courseRepository.findById(courseId)
                    .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
            courseAccessService.requireTeacherOrAdmin(teacherId, course);
        }

        String contentType = validatedContentType(file);
        validateTitle(title);

        String resourceType = determineResourceType(contentType);
        UploadedFile uploaded;
        try {
            uploaded = cloudinaryService.uploadWithMetadata(file.getBytes(), resourceType, "materials", file.getOriginalFilename());
        } catch (Exception e) {
            throw new RuntimeException("Failed to read file bytes", e);
        }

        FileType fileType = determineFileTypeEnum(contentType);

        Integer fileSizeKb = (int) ((file.getSize() + 1023) / 1024);

        TeachingMaterial material = TeachingMaterial.builder()
                .title(title.trim())
                .fileUrl(uploaded.url())
                .cloudinaryPublicId(uploaded.publicId())
                .cloudinaryResourceType(uploaded.resourceType())
                .fileType(fileType)
                .fileSizeKb(fileSizeKb)
                .course(course)
                .teacher(teacher)
                .isLivePresenting(false)
                .build();

        TeachingMaterial savedMaterial = teachingMaterialRepository.save(material);
        events.publishEvent(new TeachingMaterialChangedEvent(savedMaterial.getId(), Change.CREATED));
        if (course != null) {
            announcementService.notifyCourseStudents(course, NotificationType.NEW_MATERIAL, "Tài liệu mới",
                    "Khóa học " + course.getName() + " có tài liệu mới: " + savedMaterial.getTitle(),
                    "material-created:" + savedMaterial.getId(),
                    NotificationOutboxService.target("MATERIAL", "courseId", course.getId(),
                            "materialId", savedMaterial.getId()));
        }
        return classroomMapper.toTeachingMaterialResponse(savedMaterial);
    }

    public List<TeachingMaterialResponse> getMaterialsByCourse(Long actorId, Long courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> ErrorCode.COURSE_NOT_FOUND.toException());
        courseAccessService.requireCourseViewer(actorId, course);
        List<TeachingMaterial> materials = teachingMaterialRepository.findAllByCourseId(courseId);
        List<TeachingMaterialResponse> responses = materials.stream()
                .map(classroomMapper::toTeachingMaterialResponse)
                .collect(Collectors.toList());
        TutorDocumentService tutor = tutorDocuments == null ? null : tutorDocuments.getIfAvailable();
        if (tutor != null) {
            Map<Long, FileType> fileTypes = new HashMap<>();
            materials.forEach(material -> fileTypes.put(material.getId(), material.getFileType()));
            Map<Long, String> statuses = tutor.aiStatuses(fileTypes);
            responses.forEach(response -> response.setAiStatus(statuses.get(response.getId())));
        }
        return responses;
    }

    @Transactional
    public void deleteMaterial(Long courseId, Long materialId, Long teacherId) {
        TeachingMaterial material = teachingMaterialRepository.findById(materialId)
                .orElseThrow(() -> ErrorCode.MATERIAL_NOT_FOUND.toException());

        if (material.getCourse() == null || !material.getCourse().getId().equals(courseId)) {
            throw ErrorCode.MATERIAL_NOT_FOUND.toException();
        }
        courseAccessService.requireOwnerOrAdmin(teacherId, material.getCourse(), uploaderOf(material));
        // Lessons of the syllabus pointing at it (foreign key without ON DELETE) keep existing, without the material.
        syllabusItemRepository.detachMaterial(material.getId());
        teachingMaterialRepository.delete(material);
        events.publishEvent(new TeachingMaterialChangedEvent(material.getId(), Change.DELETED));
        storedFileStore.queueMaterialDeletion(material.getId(), material.getFileUrl(),
                material.getCloudinaryPublicId(), material.getCloudinaryResourceType());
    }

    @Transactional
    public TeachingMaterialResponse updateMaterialInfo(Long materialId, Long teacherId, String title, Long courseId) {
        TeachingMaterial material = teachingMaterialRepository.findById(materialId)
                .orElseThrow(() -> ErrorCode.MATERIAL_NOT_FOUND.toException());

        if (material.getCourse() == null || !material.getCourse().getId().equals(courseId)) {
            throw ErrorCode.MATERIAL_NOT_FOUND.toException();
        }
        courseAccessService.requireOwnerOrAdmin(teacherId, material.getCourse(), uploaderOf(material));

        if (title != null) {
            validateTitle(title);
            material.setTitle(title.trim());
        }

        TeachingMaterial saved = teachingMaterialRepository.save(material);
        events.publishEvent(new TeachingMaterialChangedEvent(saved.getId(), Change.RENAMED));
        return classroomMapper.toTeachingMaterialResponse(saved);
    }

    /**
     * Replaces the stored file of a material (optionally renaming it). The new file is validated and uploaded
     * first; the old Cloudinary object is queued for cleanup in the same transaction, so a failed save keeps it.
     */
    @Transactional
    public TeachingMaterialResponse replaceMaterialFile(Long materialId, Long teacherId, Long courseId,
            MultipartFile file, String title) {
        TeachingMaterial material = teachingMaterialRepository.findById(materialId)
                .orElseThrow(() -> ErrorCode.MATERIAL_NOT_FOUND.toException());
        if (material.getCourse() == null || !material.getCourse().getId().equals(courseId)) {
            throw ErrorCode.MATERIAL_NOT_FOUND.toException();
        }
        courseAccessService.requireOwnerOrAdmin(teacherId, material.getCourse(), uploaderOf(material));

        String contentType = validatedContentType(file);
        if (title != null && !title.isBlank()) {
            validateTitle(title);
        }

        String resourceType = determineResourceType(contentType);
        UploadedFile uploaded;
        try {
            uploaded = cloudinaryService.uploadWithMetadata(file.getBytes(), resourceType, "materials", file.getOriginalFilename());
        } catch (Exception e) {
            throw new RuntimeException("Failed to read file bytes", e);
        }

        String oldUrl = material.getFileUrl();
        String oldPublicId = material.getCloudinaryPublicId();
        String oldResourceType = material.getCloudinaryResourceType();

        material.setFileUrl(uploaded.url());
        material.setCloudinaryPublicId(uploaded.publicId());
        material.setCloudinaryResourceType(uploaded.resourceType());
        material.setFileType(determineFileTypeEnum(contentType));
        material.setFileSizeKb((int) ((file.getSize() + 1023) / 1024));
        if (title != null && !title.isBlank()) {
            material.setTitle(title.trim());
        }
        TeachingMaterial saved = teachingMaterialRepository.save(material);
        events.publishEvent(new TeachingMaterialChangedEvent(saved.getId(), Change.FILE_REPLACED));
        storedFileStore.queueMaterialDeletion(material.getId(), oldUrl, oldPublicId, oldResourceType);
        return classroomMapper.toTeachingMaterialResponse(saved);
    }

    private String determineResourceType(String contentType) {
        if (contentType != null && contentType.startsWith("video/"))
            return "video";
        // PDFs are stored as raw files. Their public delivery can still be blocked by the account's PDF restriction;
        // /view and /download then fetch them through the signed link and set the PDF content type themselves.
        if ("application/pdf".equals(contentType))
            return "raw";
        // Cloudinary's video resource type also supports audio playback/delivery.
        if (contentType != null && contentType.startsWith("audio/"))
            return "video";
        if (contentType != null && contentType.startsWith("image/"))
            return "image";
        return "raw";
    }

    private FileType determineFileTypeEnum(String contentType) {
        if (contentType == null)
            return FileType.OTHER;
        if (contentType.contains("pdf"))
            return FileType.PDF;
        if (contentType.contains("wordprocessingml"))
            return FileType.DOCX;
        if (contentType.contains("powerpoint") || contentType.contains("presentation"))
            return FileType.PPTX;
        if (contentType.contains("spreadsheetml"))
            return FileType.XLSX;
        if (contentType.startsWith("video/"))
            return FileType.MP4;
        if (contentType.startsWith("audio/"))
            return FileType.MP3;
        if (contentType.startsWith("image/"))
            return FileType.OTHER;
        return FileType.OTHER;
    }

    /** Serves legacy Cloudinary raw files through an authorized inline/download response. */
    public MaterialContent getMaterialContent(Long actorId, Long courseId, Long materialId) {
        TeachingMaterial material = teachingMaterialRepository.findById(materialId)
                .orElseThrow(() -> ErrorCode.MATERIAL_NOT_FOUND.toException());
        if (material.getCourse() == null || !material.getCourse().getId().equals(courseId)) {
            throw ErrorCode.MATERIAL_NOT_FOUND.toException();
        }
        courseAccessService.requireCourseViewer(actorId, material.getCourse());
        return fetchContent(material);
    }

    /** The stored file of a material for the AI tutor's background reader; access is checked when a user asks. */
    public byte[] contentForTutor(Long materialId) {
        TeachingMaterial material = teachingMaterialRepository.findById(materialId)
                .orElseThrow(() -> ErrorCode.MATERIAL_NOT_FOUND.toException());
        return fetchContent(material).bytes();
    }

    private MaterialContent fetchContent(TeachingMaterial material) {
        HttpResponse<byte[]> response = fetch(material, material.getFileUrl());
        if (isDeliveryBlocked(response.statusCode()) && signedDownloadPossible(material)) {
            // Cloudinary blocks public delivery of PDFs stored as images (HTTP 401); the signed API link is allowed.
            String signedUrl;
            try {
                signedUrl = cloudinaryService.signedDownloadUrl(material.getCloudinaryPublicId(),
                        material.getCloudinaryResourceType(), extension(material.getFileType()));
            } catch (RuntimeException exception) {
                throw contentUnavailable(material, exception.toString());
            }
            response = fetch(material, signedUrl);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw contentUnavailable(material, "HTTP " + response.statusCode());
        }
        String remoteContentType = response.headers().firstValue("Content-Type")
                .map(value -> value.split(";", 2)[0]).orElse(null);
        String contentType = mimeType(material.getFileType(), remoteContentType);
        return new MaterialContent(response.body(), contentType, downloadName(material, contentType));
    }

    private HttpResponse<byte[]> fetch(TeachingMaterial material, String url) {
        try {
            return httpClient.send(HttpRequest.newBuilder(URI.create(url))
                    .timeout(CONTENT_REQUEST_TIMEOUT)
                    .GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw contentUnavailable(material, exception.toString());
        } catch (IOException | IllegalArgumentException exception) {
            throw contentUnavailable(material, exception.toString());
        }
    }

    private static boolean isDeliveryBlocked(int status) {
        return status == 401 || status == 403 || status == 404;
    }

    /**
     * Any stored Cloudinary file of a known type can be fetched through the signed link: the account's PDF delivery
     * restriction answers 401 "deny or ACL failure" for PDFs stored as raw files too, not only as images.
     */
    private static boolean signedDownloadPossible(TeachingMaterial material) {
        return material.getCloudinaryPublicId() != null && material.getCloudinaryResourceType() != null
                && extension(material.getFileType()) != null;
    }

    private static String extension(FileType type) {
        return switch (type) {
            case PDF -> "pdf"; case DOCX -> "docx"; case PPTX -> "pptx"; case XLSX -> "xlsx";
            case MP4 -> "mp4"; case MP3 -> "mp3";
            default -> null;
        };
    }

    /** Storage failures are not server bugs: log the cause once and return a mapped 502 instead of a 500 stack trace. */
    private RuntimeException contentUnavailable(TeachingMaterial material, String cause) {
        log.warn("Could not fetch teaching material content: materialId={}, host={}, cause={}",
                material.getId(), hostOf(material.getFileUrl()), cause);
        return ErrorCode.MATERIAL_CONTENT_UNAVAILABLE.toException();
    }

    private static String hostOf(String url) {
        try {
            return URI.create(url).getHost();
        } catch (IllegalArgumentException exception) {
            return "invalid-url";
        }
    }

    public record MaterialContent(byte[] bytes, String contentType, String filename) {}

    private String mimeType(FileType type, String remoteContentType) {
        if (remoteContentType != null && remoteContentType.startsWith("image/")) return remoteContentType;
        return switch (type) {
            case PDF -> "application/pdf";
            case DOCX -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case PPTX -> "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            case XLSX -> XLSX;
            case MP4 -> "video/mp4";
            case MP3 -> "audio/mpeg";
            default -> "application/octet-stream";
        };
    }

    private String downloadName(TeachingMaterial material, String contentType) {
        String extension = switch (material.getFileType()) {
            case PDF -> ".pdf"; case DOCX -> ".docx"; case PPTX -> ".pptx"; case XLSX -> ".xlsx";
            case MP4 -> ".mp4"; case MP3 -> ".mp3";
            default -> imageExtension(contentType);
        };
        return "/files/" + material.getId() + extension;
    }

    private String imageExtension(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".file";
        };
    }

    /**
     * Size, type and real content of an uploaded file. The type comes from the browser when it is one we accept,
     * otherwise from the extension; either way the bytes must match it.
     */
    private String validatedContentType(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Vui lòng chọn tệp tải lên");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Tệp vượt quá 10 MB");
        }
        String browserType = file.getContentType() == null ? "" : file.getContentType().split(";", 2)[0].strip();
        String contentType = ALLOWED_CONTENT_TYPES.contains(browserType)
                ? browserType
                : CONTENT_TYPE_BY_EXTENSION.get(extensionOf(file.getOriginalFilename()));
        if (contentType == null) {
            throw new AppException(ErrorCode.INVALID_REQUEST,
                    "Chỉ hỗ trợ PDF, Word (.docx), PowerPoint (.pptx), Excel (.xlsx), MP4, MP3 và ảnh JPG/PNG/WebP");
        }
        try {
            contentValidator.validate(file.getBytes(), contentType);
        } catch (IOException | AppException exception) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Tệp bị hỏng hoặc nội dung không đúng định dạng");
        }
        return contentType;
    }

    private static String extensionOf(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private void validateTitle(String title) {
        if (title == null || title.trim().isEmpty() || title.trim().length() > 300) {
            throw ErrorCode.INVALID_REQUEST.toException();
        }
    }

    /** Who uploaded the material: the course's teacher may change only their own uploads. */
    private static Long uploaderOf(TeachingMaterial material) {
        return material.getTeacher() != null ? material.getTeacher().getId() : null;
    }
}
