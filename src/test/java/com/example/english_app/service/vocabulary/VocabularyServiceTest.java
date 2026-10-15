package com.example.english_app.service.vocabulary;

import com.example.english_app.dto.response.VocabularyResponse;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.repository.user.UserRepository;
import com.example.english_app.repository.vocabulary.StudentVocabularyProgressRepository;
import com.example.english_app.repository.vocabulary.TopicRepository;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.example.english_app.service.gamification.MinigameQuestions;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.example.english_app.constant.MinigameConstants.MISSING_AUDIO;
import static com.example.english_app.constant.MinigameConstants.MISSING_DEFINITION;
import static com.example.english_app.constant.MinigameConstants.MISSING_EXAMPLE_SENTENCE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** The playable flag the admin sees for each word. */
class VocabularyServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final VocabularyService service = new VocabularyService(vocabularyRepository, mock(TopicRepository.class),
            mock(UserRepository.class), mock(StudentVocabularyProgressRepository.class), objectMapper,
            new MinigameQuestions(vocabularyRepository, objectMapper));

    @Test
    void completeWordIsPlayable() {
        VocabularyResponse response = service.toResponse(word().build(), null);

        assertThat(response.isPlayable()).isTrue();
        assertThat(response.getMissingForGames()).isEmpty();
    }

    @Test
    void wordWithoutMeaningIsNotPlayable() {
        assertThat(missing(word().definitionVi("  "))).containsExactly(MISSING_DEFINITION);
    }

    @Test
    void wordWithoutAnyAudioIsNotPlayable() {
        assertThat(missing(word().audioUsUrl(null).audioUkUrl(null))).containsExactly(MISSING_AUDIO);
    }

    @Test
    void ukAudioAloneIsEnough() {
        assertThat(missing(word().audioUsUrl(null).audioUkUrl("https://cdn.test/luggage-uk.mp3"))).isEmpty();
    }

    @Test
    void wordWithoutExampleSentenceIsNotPlayable() {
        assertThat(missing(word().exampleSentencesJson(null))).containsExactly(MISSING_EXAMPLE_SENTENCE);
        assertThat(missing(word().exampleSentencesJson("[]"))).containsExactly(MISSING_EXAMPLE_SENTENCE);
    }

    @Test
    void exampleSentenceMustContainTheWord() {
        assertThat(missing(word().exampleSentencesJson(sentence("We packed our bags.")))).containsExactly(MISSING_EXAMPLE_SENTENCE);
    }

    @Test
    void everyMissingPieceIsListed() {
        assertThat(missing(word().definitionVi(null).audioUsUrl(null).exampleSentencesJson(null)))
                .containsExactly(MISSING_DEFINITION, MISSING_AUDIO, MISSING_EXAMPLE_SENTENCE);
    }

    private List<String> missing(Vocabulary.VocabularyBuilder word) {
        VocabularyResponse response = service.toResponse(word.build(), null);
        assertThat(response.isPlayable()).isEqualTo(response.getMissingForGames().isEmpty());
        return response.getMissingForGames();
    }

    private static Vocabulary.VocabularyBuilder word() {
        return Vocabulary.builder().id(8L).word("luggage").definitionVi("Hành lý").status(VocabularyStatus.PUBLISHED)
                .audioUsUrl("https://cdn.test/luggage-us.mp3")
                .exampleSentencesJson(sentence("Please put your luggage here."));
    }

    private static String sentence(String text) {
        return "[{\"sentence\": \"" + text + "\", \"translationVi\": \"x\"}]";
    }
}
