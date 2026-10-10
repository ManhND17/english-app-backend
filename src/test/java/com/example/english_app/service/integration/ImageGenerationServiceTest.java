package com.example.english_app.service.integration;

import com.example.english_app.repository.vocabulary.VocabularyRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ImageGenerationServiceTest {

    @Test
    void promptIsOnlyTheWordAndIsFullyEncoded() {
        assertThat(ImageGenerationService.imageUrl(" rock & roll "))
                .isEqualTo("https://image.pollinations.ai/prompt/rock%20%26%20roll%20cartoon%20illustration");
        assertThat(ImageGenerationService.imageUrl("what?/#"))
                .isEqualTo("https://image.pollinations.ai/prompt/what%3F%2F%23%20cartoon%20illustration");
    }

    @Test
    void failedGenerationIsRetriedThenLeavesVocabularyWithoutImage() throws Exception {
        VocabularyRepository repository = mock(VocabularyRepository.class);
        ImageGenerationService service = spy(new ImageGenerationService(mock(CloudinaryService.class), repository));
        doThrow(new IllegalStateException("HTTP 502")).when(service).generateImage("apple");

        service.generateForVocabulary(7L, "apple");

        verify(service, times(ImageGenerationService.MAX_ATTEMPTS)).generateImage("apple");
        verify(repository, never()).attachImageIfMissing(anyLong(), anyString());
    }

    @Test
    void generatedImageIsAttachedToTheVocabulary() throws Exception {
        VocabularyRepository repository = mock(VocabularyRepository.class);
        ImageGenerationService service = spy(new ImageGenerationService(mock(CloudinaryService.class), repository));
        doReturn("https://cdn.test/apple.png").when(service).generateImage("apple");

        service.generateForVocabulary(7L, "apple");

        verify(repository).attachImageIfMissing(7L, "https://cdn.test/apple.png");
    }
}
