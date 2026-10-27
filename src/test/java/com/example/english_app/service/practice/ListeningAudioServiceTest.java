package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.AdminSkillExerciseResponse;
import com.example.english_app.entity.enums.Role;
import com.example.english_app.entity.user.User;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.audio.AzureTtsService;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.storage.StoredFileStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ListeningAudioServiceTest {

    @Mock
    private SkillExerciseAudioStore audioStore;
    @Mock
    private ListeningSsmlBuilder ssmlBuilder;
    @Mock
    private AzureTtsService azureTtsService;
    @Mock
    private CloudinaryService cloudinaryService;
    @Mock
    private StoredFileStore storedFileStore;
    @Mock
    private SkillExerciseAdminService adminService;

    private ListeningAudioService service;
    private byte[] mp3;

    @BeforeEach
    void setUp() {
        service = new ListeningAudioService(
                audioStore, ssmlBuilder, azureTtsService, cloudinaryService, storedFileStore, adminService);
        mp3 = new byte[600];
        mp3[0] = 'I';
        mp3[1] = 'D';
        mp3[2] = '3';
    }

    @Test
    void synthesizesUploadsAndAttachesMeasuredDuration() {
        AdminSkillExerciseResponse response = org.mockito.Mockito.mock(AdminSkillExerciseResponse.class);
        stubUntilUpload(45.2);
        when(adminService.get(9L)).thenReturn(response);

        AdminSkillExerciseResponse actual = service.generate(9L);

        assertThat(actual).isSameAs(response);
        verify(azureTtsService).synthesizeSsml("<speak>script</speak>");
        verify(cloudinaryService).uploadWithMetadataStaged(mp3, "video", "skill-exercises/listening");
        verify(audioStore).attach(9L, "A: Hello.\nB: Hi.", "https://cdn/audio.mp3", (short) 46);
        verify(storedFileStore).activate(77L);
        verify(storedFileStore, never()).queueDeletionByUrl(any());
    }

    @Test
    void explicitActorOverloadLoadsSourceWithActor() {
        User teacher = User.builder().id(15L).role(Role.TEACHER).build();
        AdminSkillExerciseResponse response = org.mockito.Mockito.mock(AdminSkillExerciseResponse.class);
        when(audioStore.loadSource(9L, teacher)).thenReturn(
                new SkillExerciseAudioStore.AudioSource(9L, "A: Hello.\nB: Hi."));
        when(ssmlBuilder.build(any())).thenReturn("<speak>script</speak>");
        when(azureTtsService.synthesizeSsml(any())).thenReturn(mp3);
        when(cloudinaryService.uploadWithMetadataStaged(mp3, "video", "skill-exercises/listening"))
                .thenReturn(new CloudinaryService.UploadedFile(
                        "https://cdn/audio.mp3", "skill-exercises/listening_1", "video", 45.0, 77L));
        when(adminService.get(9L)).thenReturn(response);

        AdminSkillExerciseResponse actual = service.generate(9L, teacher);

        assertThat(actual).isSameAs(response);
        verify(audioStore).loadSource(9L, teacher);
        verify(audioStore, never()).loadSource(9L);
        verify(audioStore).attach(9L, "A: Hello.\nB: Hi.", "https://cdn/audio.mp3", (short) 45);
    }

    @Test
    void unsupportedDurationQueuesNewUploadAndDoesNotAttach() {
        stubUntilUpload(12.0);

        assertThatThrownBy(() -> service.generate(9L))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.LISTENING_AUDIO_FAILED));

        verify(storedFileStore).queueDeletionByUrl("https://cdn/audio.mp3");
        verify(audioStore, never()).attach(any(), any(), any(), anyShort());
    }

    @Test
    void staleTranscriptQueuesUploadAndPreservesEditConflict() {
        stubUntilUpload(45.0);
        org.mockito.Mockito.doThrow(ErrorCode.EXERCISE_EDIT_CONFLICT.toException())
                .when(audioStore).attach(eq(9L), any(), any(), eq((short) 45));

        assertThatThrownBy(() -> service.generate(9L))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.EXERCISE_EDIT_CONFLICT));

        verify(storedFileStore).queueDeletionByUrl("https://cdn/audio.mp3");
    }

    @Test
    void activationFailureDoesNotFailAnAlreadyAttachedAudio() {
        AdminSkillExerciseResponse response = org.mockito.Mockito.mock(AdminSkillExerciseResponse.class);
        stubUntilUpload(45.0);
        org.mockito.Mockito.doThrow(new IllegalStateException("database temporarily unavailable"))
                .when(storedFileStore).activate(77L);
        when(adminService.get(9L)).thenReturn(response);

        assertThat(service.generate(9L)).isSameAs(response);

        verify(audioStore).attach(9L, "A: Hello.\nB: Hi.", "https://cdn/audio.mp3", (short) 45);
        verify(storedFileStore, never()).queueDeletionByUrl(any());
    }

    @Test
    void providerFailureIsMappedWithoutCreatingStorageGarbage() {
        when(audioStore.loadSource(9L)).thenReturn(
                new SkillExerciseAudioStore.AudioSource(9L, "A: Hello.\nB: Hi."));
        when(ssmlBuilder.build(any())).thenReturn("<speak>script</speak>");
        when(azureTtsService.synthesizeSsml(any()))
                .thenThrow(ErrorCode.AUDIO_PROCESSING_FAILED.toException());

        assertThatThrownBy(() -> service.generate(9L))
                .isInstanceOfSatisfying(AppException.class,
                        exception -> assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.LISTENING_AUDIO_FAILED));

        verify(cloudinaryService, never()).uploadWithMetadataStaged(any(), any(), any());
        verify(storedFileStore, never()).queueDeletionByUrl(any());
    }

    private void stubUntilUpload(double duration) {
        when(audioStore.loadSource(9L)).thenReturn(
                new SkillExerciseAudioStore.AudioSource(9L, "A: Hello.\nB: Hi."));
        when(ssmlBuilder.build(any())).thenReturn("<speak>script</speak>");
        when(azureTtsService.synthesizeSsml(any())).thenReturn(mp3);
        when(cloudinaryService.uploadWithMetadataStaged(mp3, "video", "skill-exercises/listening"))
                .thenReturn(new CloudinaryService.UploadedFile(
                        "https://cdn/audio.mp3", "skill-exercises/listening_1", "video", duration, 77L));
    }
}
