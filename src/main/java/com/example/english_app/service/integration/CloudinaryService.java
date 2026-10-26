package com.example.english_app.service.integration;

import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.example.english_app.service.storage.StorageLifecycleService;
import com.example.english_app.repository.storage.StoredFileRepository.StoredFile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class CloudinaryService {
    private final Cloudinary cloudinary;
    private final StorageLifecycleService lifecycle;

    public record UploadedFile(
            String url,
            String publicId,
            String resourceType,
            Double durationSeconds,
            Long storageRecordId) {
        public UploadedFile(String url, String publicId, String resourceType) {
            this(url, publicId, resourceType, null, null);
        }

        public UploadedFile(String url, String publicId, String resourceType, Double durationSeconds) {
            this(url, publicId, resourceType, durationSeconds, null);
        }
    }

    public String uploadFile(byte[] fileBytes, String resourceType, String publicId, Long ownerId) {
        return upload(fileBytes, resourceType, publicId, null, true, ownerId).url();
    }

    public String uploadFile(byte[] fileBytes, String resourceType, String publicId) {
        return uploadFile(fileBytes, resourceType, publicId, null);
    }

    public UploadedFile uploadWithMetadata(byte[] fileBytes, String resourceType, String keyPrefix) {
        return uploadWithMetadata(fileBytes, resourceType, keyPrefix, null);
    }

    /** Keeps the stored-file record PENDING until its owning DB aggregate commits. */
    public UploadedFile uploadWithMetadataStaged(byte[] fileBytes, String resourceType, String keyPrefix) {
        return upload(fileBytes, resourceType, keyPrefix, null, false, null);
    }

    /**
     * Raw files need their extension in the public id; otherwise Cloudinary delivers
     * them as an unnamed download and browsers cannot determine how to display them.
     */
    public UploadedFile uploadWithMetadata(byte[] fileBytes, String resourceType, String keyPrefix, String originalFilename) {
        return upload(fileBytes, resourceType, keyPrefix, originalFilename, true, null);
    }

    public UploadedFile uploadWithMetadata(byte[] fileBytes, String resourceType, String keyPrefix, String originalFilename, Long ownerId) {
        return upload(fileBytes, resourceType, keyPrefix, originalFilename, true, ownerId);
    }

    private UploadedFile upload(
            byte[] fileBytes,
            String resourceType,
            String keyPrefix,
            String originalFilename,
            boolean activateImmediately,
            Long ownerId) {
        if (keyPrefix == null || keyPrefix.isBlank()) throw new IllegalArgumentException("Public id is required");
        String publicId = keyPrefix + "_" + UUID.randomUUID() + extensionForRawFile(resourceType, originalFilename);
        StoredFile file = lifecycle.begin("CLOUDINARY", publicId, resourceType, fileBytes, ownerId);
        try {
            Map<?, ?> uploadResult = cloudinary.uploader().upload(fileBytes, ObjectUtils.asMap(
                    "resource_type", resourceType,
                    "public_id", publicId,
                    "overwrite", false));
            if (!publicId.equals(uploadResult.get("public_id"))) {
                throw new IllegalStateException("Cloudinary returned an unexpected public id");
            }
            String url = uploadResult.get("secure_url").toString();
            Double durationSeconds = uploadResult.get("duration") instanceof Number duration
                    ? duration.doubleValue()
                    : null;
            if (activateImmediately) {
                lifecycle.uploaded(file, url);
            } else {
                lifecycle.uploadedPending(file, url);
            }
            return new UploadedFile(url, publicId, resourceType, durationSeconds, file.id());
        } catch (Exception e) {
            lifecycle.failed(file);
            log.error("Failed to upload file to Cloudinary", e);
            throw new RuntimeException("Failed to upload file to Cloudinary", e);
        }
    }

    private String extensionForRawFile(String resourceType, String originalFilename) {
        if (!"raw".equals(resourceType) || originalFilename == null) return "";
        int extensionIndex = originalFilename.lastIndexOf('.');
        if (extensionIndex < 0 || extensionIndex == originalFilename.length() - 1) return "";
        String extension = originalFilename.substring(extensionIndex).toLowerCase();
        return extension.matches("\\.[a-z0-9]{1,10}") ? extension : "";
    }

    /**
     * Signed Admin API download link (valid about one hour). It works even when public delivery of the file type is
     * blocked, which Cloudinary does by default for PDFs stored as {@code image}.
     */
    public String signedDownloadUrl(String publicId, String resourceType, String format) {
        try {
            return cloudinary.privateDownload(publicId, format, ObjectUtils.asMap(
                    "resource_type", resourceType,
                    "type", "upload"));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot sign Cloudinary download", e);
        }
    }

    public void deleteFile(String publicId, String resourceType) {
        try {
            Map<?, ?> result = cloudinary.uploader().destroy(publicId, ObjectUtils.asMap(
                    "resource_type", resourceType,
                    "invalidate", true));
            if (!"ok".equals(result.get("result")) && !"not found".equals(result.get("result"))) {
                throw new IllegalStateException("Cloudinary did not confirm deletion");
            }
        } catch (Exception e) {
            log.error("Failed to delete Cloudinary file: publicId={}", publicId, e);
            throw new RuntimeException("Failed to delete file from Cloudinary", e);
        }
    }
}

