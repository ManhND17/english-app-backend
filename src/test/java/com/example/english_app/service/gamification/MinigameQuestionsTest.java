package com.example.english_app.service.gamification;

import com.example.english_app.constant.MinigameConstants;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.GameType;
import com.example.english_app.entity.enums.VocabularyStatus;
import com.example.english_app.entity.vocabulary.MinigameRoundQuestion;
import com.example.english_app.entity.vocabulary.Topic;
import com.example.english_app.entity.vocabulary.Vocabulary;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.example.english_app.repository.vocabulary.VocabularyRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MinigameQuestionsTest {

    private static final Topic TRAVEL = Topic.builder().id((short) 3).build();

    private final VocabularyRepository vocabularyRepository = mock(VocabularyRepository.class);
    private final MinigameQuestions generator =
            new MinigameQuestions(vocabularyRepository, new ObjectMapper(), new Random(7));

    @Test
    void fourQuestionsEasiestFirst() {
        givenTopicWords(word(2L, "luggage", "hành lý"), word(3L, "passport", "hộ chiếu"), word(4L, "ticket", "vé"));

        List<MinigameRoundQuestion> questions = generator.generate(travel());

        assertThat(questions).extracting(MinigameRoundQuestion::getGameType).containsExactly(
                GameType.MATCHING_FLASH, GameType.LISTEN_CHOOSE, GameType.WORD_SCRAMBLE, GameType.FILL_CONTEXT);
        assertThat(questions).extracting(MinigameRoundQuestion::getPosition)
                .containsExactly((short) 1, (short) 2, (short) 3, (short) 4);
    }

    @Test
    void choiceQuestionsKeyTheRightAnswerAmongFourDistinctOptions() {
        givenTopicWords(word(2L, "luggage", "hành lý"), word(3L, "passport", "hộ chiếu"), word(4L, "ticket", "vé"));

        List<MinigameRoundQuestion> questions = generator.generate(travel());

        assertRightOption(questions.get(0), "du lịch");
        assertRightOption(questions.get(1), "travel");
        assertThat(questions.get(1).getPrompt().path("audioUrl").asText()).isEqualTo("https://audio/travel.mp3");
    }

    @Test
    void wrongChoicesSkipWordsWithTheSameMeaning() {
        givenTopicWords(word(2L, "journey", "du lịch"), word(3L, "passport", "hộ chiếu"), word(4L, "ticket", "vé"),
                word(5L, "luggage", "hành lý"));

        MinigameRoundQuestion matching = generator.generate(travel()).get(0);

        assertThat(optionTexts(matching)).doesNotHaveDuplicates().containsOnlyOnce("du lịch");
        assertThat(optionTexts(matching)).doesNotContain("journey");
    }

    @Test
    void topicWithTooFewWordsBorrowsFromTheSameCefrLevel() {
        givenTopicWords(word(2L, "luggage", "hành lý"));
        when(vocabularyRepository.findDistractorsByCefr(eq(CefrLevel.A2), eq((short) 3), any()))
                .thenReturn(List.of(word(8L, "kitchen", "nhà bếp"), word(9L, "window", "cửa sổ")));

        MinigameRoundQuestion listen = generator.generate(travel()).get(1);

        assertThat(optionTexts(listen)).containsExactlyInAnyOrder("travel", "luggage", "kitchen", "window");
    }

    @Test
    void fillContextBlanksTheInflectedFormUsedInTheSentence() {
        givenTopicWords(word(2L, "luggage", "hành lý"), word(3L, "passport", "hộ chiếu"), word(4L, "ticket", "vé"));

        MinigameRoundQuestion fill = generator.generate(travel()).get(3);

        assertThat(fill.getExpectedAnswer()).isEqualTo("travelled");
        assertThat(fill.getPrompt().path("sentence").asText()).isEqualTo("We ____ to Hue last summer.");
        assertThat(fill.getPrompt().path("translationVi").asText()).isEqualTo("Chúng tôi đã đi Huế hè năm ngoái.");
        assertThat(fill.getOptions()).isNull();
    }

    @Test
    void wordScrambleShufflesTheLettersOfEachWord() {
        givenTopicWords(word(2L, "luggage", "hành lý"), word(3L, "passport", "hộ chiếu"), word(4L, "ticket", "vé"));

        MinigameRoundQuestion scramble = generator.generate(travel()).get(2);

        List<String> letters = new ArrayList<>();
        scramble.getPrompt().path("letters").forEach(letter -> letters.add(letter.asText()));
        assertThat(letters).containsExactlyInAnyOrder("t", "r", "a", "v", "e", "l");
        assertThat(String.join("", letters)).isNotEqualTo("travel");
        assertThat(scramble.getPrompt().path("wordLengths").get(0).asInt()).isEqualTo(6);
        assertThat(scramble.getExpectedAnswer()).isEqualTo("travel");
    }

    @Test
    void inflectionPatternCoversRegularForms() {
        assertThat(MinigameQuestions.wordPattern("make").matcher("She is making tea").find()).isTrue();
        assertThat(MinigameQuestions.wordPattern("study").matcher("He studies hard").find()).isTrue();
        assertThat(MinigameQuestions.wordPattern("stop").matcher("The bus stopped").find()).isTrue();
        assertThat(MinigameQuestions.wordPattern("art").matcher("A smart idea").find()).isFalse();
        assertThat(MinigameQuestions.wordPattern("check in").matcher("Please check in early").find()).isTrue();
    }

    @Test
    void wordWithoutAudioOrMatchingSentenceIsNotPlayable() {
        Vocabulary noAudio = travel();
        noAudio.setAudioUsUrl(null);
        noAudio.setExampleSentencesJson("[{\"en\": \"Nothing to see here.\", \"vi\": \"...\"}]");

        assertThat(generator.missingForGames(noAudio))
                .containsExactly(MinigameConstants.MISSING_AUDIO, MinigameConstants.MISSING_EXAMPLE_SENTENCE);
        AppException error = assertThrows(AppException.class, () -> generator.generate(noAudio));
        assertEquals(ErrorCode.VOCABULARY_NOT_PLAYABLE, error.getErrorCode());
    }

    @Test
    void unpublishedWordIsNotPlayable() {
        Vocabulary draft = travel();
        draft.setStatus(VocabularyStatus.DRAFT);

        AppException error = assertThrows(AppException.class, () -> generator.generate(draft));

        assertEquals(ErrorCode.VOCABULARY_NOT_PLAYABLE, error.getErrorCode());
    }

    @Test
    void notEnoughWrongChoicesMeansNotPlayable() {
        givenTopicWords(word(2L, "luggage", "hành lý"));

        AppException error = assertThrows(AppException.class, () -> generator.generate(travel()));

        assertEquals(ErrorCode.VOCABULARY_NOT_PLAYABLE, error.getErrorCode());
    }

    @Test
    void choiceAnswersCompareOptionKeys() {
        assertThat(MinigameQuestions.isCorrect(GameType.MATCHING_FLASH, "B", "B")).isTrue();
        assertThat(MinigameQuestions.isCorrect(GameType.LISTEN_CHOOSE, " b ", "B")).isTrue();
        assertThat(MinigameQuestions.isCorrect(GameType.LISTEN_CHOOSE, "C", "B")).isFalse();
    }

    @Test
    void typedAnswersIgnoreCaseExtraSpacesAndCurlyQuotes() {
        assertThat(MinigameQuestions.isCorrect(GameType.WORD_SCRAMBLE, "  Check   In ", "check in")).isTrue();
        assertThat(MinigameQuestions.isCorrect(GameType.FILL_CONTEXT, "don’t", "don't")).isTrue();
        assertThat(MinigameQuestions.isCorrect(GameType.FILL_CONTEXT, "travel", "travelled")).isFalse();
        assertThat(MinigameQuestions.isCorrect(GameType.WORD_SCRAMBLE, null, "luggage")).isFalse();
    }

    private void givenTopicWords(Vocabulary... words) {
        when(vocabularyRepository.findDistractorsInTopic(eq((short) 3), eq(1L), any())).thenReturn(List.of(words));
    }

    private static void assertRightOption(MinigameRoundQuestion question, String rightText) {
        assertThat(question.getOptions()).hasSize(4);
        JsonNode right = StreamSupport.stream(question.getOptions().spliterator(), false)
                .filter(option -> option.path("key").asText().equals(question.getExpectedAnswer()))
                .findFirst().orElseThrow();
        assertThat(right.path("text").asText()).isEqualTo(rightText);
        assertThat(optionTexts(question)).doesNotHaveDuplicates();
    }

    private static List<String> optionTexts(MinigameRoundQuestion question) {
        List<String> texts = new ArrayList<>();
        question.getOptions().forEach(option -> texts.add(option.path("text").asText()));
        return texts;
    }

    private static Vocabulary travel() {
        return Vocabulary.builder().id(1L).topic(TRAVEL).word("travel").definitionVi("du lịch")
                .cefrLevel(CefrLevel.A2).status(VocabularyStatus.PUBLISHED)
                .audioUsUrl("https://audio/travel.mp3")
                .exampleSentencesJson("[{\"en\": \"We travelled to Hue last summer.\", "
                        + "\"vi\": \"Chúng tôi đã đi Huế hè năm ngoái.\"}]")
                .build();
    }

    private static Vocabulary word(Long id, String word, String meaning) {
        return Vocabulary.builder().id(id).topic(TRAVEL).word(word).definitionVi(meaning)
                .status(VocabularyStatus.PUBLISHED).build();
    }
}
