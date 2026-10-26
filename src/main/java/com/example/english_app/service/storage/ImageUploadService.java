package com.example.english_app.service.storage;

import java.io.IOException;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.integration.CloudinaryService;

import lombok.RequiredArgsConstructor;

/** Stores user-uploaded images and returns their public HTTPS URL. */
@Service
@RequiredArgsConstructor
public class ImageUploadService {
    private static final long MAX_IMAGE_SIZE_BYTES = 5L * 1024 * 1024;

    private final CloudinaryService cloudinaryService;
    private final FileContentValidator contentValidator;

    public String uploadImage(MultipartFile file, Long ownerId) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_IMAGE_SIZE_BYTES) {
            throw ErrorCode.INVALID_IMAGE_FILE.toException();
        }

        try {
            byte[] bytes = file.getBytes();
            if (!contentValidator.isImage(bytes, file.getContentType())) {
                throw ErrorCode.INVALID_IMAGE_FILE.toException();
            }
            return cloudinaryService.uploadFile(bytes, "image", "english-app/images/" + UUID.randomUUID(), ownerId);
        } catch (IOException ex) {
            throw new AppException(ErrorCode.INVALID_IMAGE_FILE, "Không thể đọc file ảnh tải lên");
        }
    }

    public String uploadImage(MultipartFile file) {
        return uploadImage(file, null);
    }
}
