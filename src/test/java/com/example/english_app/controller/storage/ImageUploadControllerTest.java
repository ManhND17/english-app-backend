package com.example.english_app.controller.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.multipart.MultipartFile;

import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.service.storage.ImageUploadService;

@ExtendWith(MockitoExtension.class)
class ImageUploadControllerTest {

    @Mock private ImageUploadService imageUploadService;
    @Mock private UserRepository userRepository;

    @InjectMocks private ImageUploadController controller;

    @Test
    void uploadImageResolvesOwnerIdFromJwtUserIdClaimWithoutDbLookup() {
        MultipartFile file = mock(MultipartFile.class);
        Authentication auth = mock(Authentication.class);
        Jwt jwt = mock(Jwt.class);
        when(auth.getPrincipal()).thenReturn(jwt);
        when(jwt.getClaim("userId")).thenReturn(99L);
        when(imageUploadService.uploadImage(file, 99L)).thenReturn("https://cdn.example/img.png");

        var response = controller.uploadImage(file, auth);

        assertThat(response.getBody().getData().getUrl()).isEqualTo("https://cdn.example/img.png");
        verify(imageUploadService).uploadImage(file, 99L);
        verifyNoInteractions(userRepository);
    }

    @Test
    void uploadImageRejectsMissingAuthenticationInsteadOfStoringNullOwner() {
        MultipartFile file = mock(MultipartFile.class);

        assertThatThrownBy(() -> controller.uploadImage(file, null))
                .isInstanceOf(AppException.class)
                .extracting(error -> ((AppException) error).getErrorCode())
                .isEqualTo(ErrorCode.UNAUTHORIZED);

        verifyNoInteractions(imageUploadService);
    }
}
