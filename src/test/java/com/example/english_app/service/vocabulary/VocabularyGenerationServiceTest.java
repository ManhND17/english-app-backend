package com.example.english_app.service.vocabulary;

import com.example.english_app.entity.user.User;
import com.example.english_app.service.user.ContentAuthorAccess;
import org.mockito.ArgumentCaptor;
import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.dto.response.AiVocabularyResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.integration.AiTextService;
import com.example.english_app.service.integration.CloudinaryService;
import com.example.english_app.service.integration.ImageGenerationService;
import com.example.english_app.service.integration.TtsGenerationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.isNull;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VocabularyGenerationServiceTest {
    final AiTextService text = mock(AiTextService.class);
    final ImageGenerationService images = mock(ImageGenerationService.class);
    final TtsGenerationService tts = mock(TtsGenerationService.class);
    final CloudinaryService cloudinary = mock(CloudinaryService.class);
    final VocabularyRepository vocabularies = mock(VocabularyRepository.class);
    final TopicRepository topics = mock(TopicRepository.class);
    final VocabularyService vocabularyService = mock(VocabularyService.class);
    final ContentAuthorAccess authorAccess = mock(ContentAuthorAccess.class);
    final VocabularyGenerationService service = new VocabularyGenerationService(text, images, tts, cloudinary,
            vocabularies, topics, vocabularyService, new ObjectMapper(), authorAccess);

    final CloudinaryService.UploadedFile image = new CloudinaryService.UploadedFile("https://cdn/img.png", "images/apple_1", "image");
    final CloudinaryService.UploadedFile audio = new CloudinaryService.UploadedFile("https://cdn/a.mp3", "audio/apple_1", "video");

    @BeforeEach void setup() {
        when(authorAccess.currentUser()).thenReturn(User.builder().id(2L).build());
        Topic topic = new Topic();
        topic.setNameEn("Food");
        when(topics.findById((short) 1)).thenReturn(Optional.of(topic));
        when(vocabularies.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @AfterEach void close() {
        service.close();
    }

    AiVocabularyResponse textData() {
        var data = new AiVocabularyResponse();
        data.setIpaTranscription("/ˈæp.əl/");
        data.setDefinitionVi("quả táo");
        return data;
    }

    @Test void savesADraftOnlyWhenImageAndAudioAreStored() {
        when(text.generateVocabularyData("apple", "Food", "A1")).thenReturn(textData());
        when(images.generateImage("apple", "Food")).thenReturn(image);
        when(tts.generateAudio("apple")).thenReturn(audio);

        VocabularyResponse response = VocabularyResponse.builder().word("apple").build();
        when(vocabularyService.toResponse(any(), isNull())).thenReturn(response);

        assertThat(service.generate(" apple ", (short) 1, CefrLevel.A1)).isSameAs(response);

        ArgumentCaptor<Vocabulary> captor = ArgumentCaptor.forClass(Vocabulary.class);
        verify(vocabularyService).toResponse(captor.capture(), isNull());
        Vocabulary saved = captor.getValue();

        assertThat(saved.getWord()).isEqualTo("apple");
        assertThat(saved.getImageUrl()).isEqualTo("https://cdn/img.png");
        assertThat(saved.getAudioUsUrl()).isEqualTo("https://cdn/a.mp3");
        assertThat(saved.getStatus()).isEqualTo(VocabularyStatus.DRAFT);
        verify(cloudinary, never()).deleteFile(anyString(), anyString());
    }

    @Test void duplicateWordCallsNoProvider() {
        when(vocabularies.existsByWord("apple")).thenReturn(true);

        assertThatThrownBy(() -> service.generate("apple", (short) 1, CefrLevel.A1))
                .extracting("errorCode").isEqualTo(ErrorCode.VOCABULARY_ALREADY_EXISTS);
        verifyNoInteractions(text, images, tts);
    }

    @Test void unknownTopicIsNotFound() {
        assertThatThrownBy(() -> service.generate("apple", (short) 9, CefrLevel.A1))
                .extracting("errorCode").isEqualTo(ErrorCode.TOPIC_NOT_FOUND);
    }

    @Test void failedTextRemovesTheUploadedImageAndAudio() {
        when(text.generateVocabularyData(any(), any(), any())).thenThrow(new IllegalStateException("gemini down"));
        when(images.generateImage("apple", "Food")).thenReturn(image);
        when(tts.generateAudio("apple")).thenReturn(audio);

        assertThatThrownBy(() -> service.generate("apple", (short) 1, CefrLevel.A1))
                .extracting("errorCode").isEqualTo(ErrorCode.VOCABULARY_GENERATION_FAILED)
                .isNotNull();
        verify(cloudinary).deleteFile("images/apple_1", "image");
        verify(cloudinary).deleteFile("audio/apple_1", "video");
        verify(vocabularies, never()).save(any());
    }

    @Test void rejectedImageKeepsItsErrorAndRemovesTheAudio() {
        when(text.generateVocabularyData(any(), any(), any())).thenReturn(textData());
        when(images.generateImage("apple", "Food")).thenThrow(ErrorCode.IMAGE_PROVIDER_REJECTED.toException());
        when(tts.generateAudio("apple")).thenReturn(audio);

        assertThatThrownBy(() -> service.generate("apple", (short) 1, CefrLevel.A1))
                .extracting("errorCode").isEqualTo(ErrorCode.IMAGE_PROVIDER_REJECTED);
        verify(cloudinary).deleteFile("audio/apple_1", "video");
        verify(cloudinary, never()).deleteFile(eq("images/apple_1"), anyString());
    }
}
