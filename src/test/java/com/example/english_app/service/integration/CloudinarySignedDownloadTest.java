package com.example.english_app.service.integration;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.example.english_app.service.storage.StorageLifecycleService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class CloudinarySignedDownloadTest {

    @Test
    void signedLinkUsesTheAdminDownloadEndpointOfUploadedFiles() {
        Cloudinary cloudinary = new Cloudinary(ObjectUtils.asMap(
                "cloud_name", "demo-cloud", "api_key", "123456", "api_secret", "test-secret"));
        CloudinaryService service = new CloudinaryService(cloudinary, mock(StorageLifecycleService.class));

        String url = service.signedDownloadUrl("materials_abc", "image", "pdf");

        assertThat(url).startsWith("https://api.cloudinary.com/v1_1/demo-cloud/image/download?")
                .contains("public_id=materials_abc").contains("format=pdf").contains("type=upload")
                .contains("signature=").contains("api_key=123456");
    }
}
