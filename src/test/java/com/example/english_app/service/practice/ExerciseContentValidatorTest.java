package com.example.english_app.service.practice;

import com.example.english_app.dto.response.practice.ExerciseContentValidationResponse;
import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.ExerciseItemType;
import com.example.english_app.entity.enums.PracticeSkill;
import com.example.english_app.entity.practice.GrammarPoint;
import com.example.english_app.entity.practice.SkillExercise;
import com.example.english_app.entity.practice.SkillExerciseItem;
import com.example.english_app.entity.vocabulary.Topic;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ExerciseContentValidatorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ExerciseContentValidator validator = new ExerciseContentValidator();

    @Test
    void acceptsACompleteReadingExercise() {
        SkillExercise exercise = readingExercise(words(80));

        ExerciseContentValidationResponse result = validator.validate(
                exercise, multipleChoiceItems(true), ExerciseContentValidator.Phase.PUBLISH);

        assertThat(result.valid()).isTrue();
        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void requiresFiveToEightContinuouslyPositionedItems() {
        List<SkillExerciseItem> fourItems = multipleChoiceItems(true).subList(0, 4);
        fourItems.get(3).setPosition((short) 5);

        ExerciseContentValidationResponse result = validator.validate(
                readingExercise(words(80)), fourItems, ExerciseContentValidator.Phase.DRAFT);

        assertThat(codes(result)).contains("ITEM_COUNT");

        List<SkillExerciseItem> fiveItems = new ArrayList<>(multipleChoiceItems(true));
        fiveItems.get(4).setPosition((short) 6);
        result = validator.validate(readingExercise(words(80)), fiveItems, ExerciseContentValidator.Phase.DRAFT);
        assertThat(codes(result)).contains("ITEM_POSITIONS");
    }

    @Test
    void rejectsQuestionTypesThatDoNotBelongToTheSkill() {
        List<SkillExerciseItem> items = new ArrayList<>(multipleChoiceItems(true));
        items.set(0, item((short) 1, ExerciseItemType.ERROR_CORRECTION,
                json("{\"sentence\":\"He don't run.\"}"), null, "doesn't", "Dùng doesn't."));

        ExerciseContentValidationResponse result = validator.validate(
                readingExercise(words(80)), items, ExerciseContentValidator.Phase.PUBLISH);

        assertThat(codes(result)).contains("ITEM_TYPE_NOT_ALLOWED");
    }

    @Test
    void validatesMultipleChoiceKeysUniqueTextsAndAnswer() {
        List<SkillExerciseItem> items = new ArrayList<>(multipleChoiceItems(true));
        items.get(0).setOptions(json("""
                [{"key":"A","text":"same"},{"key":"B","text":"same"},
                 {"key":"C","text":"third"},{"key":"C","text":"fourth"}]
                """));
        items.get(0).setExpectedAnswer("D");

        ExerciseContentValidationResponse result = validator.validate(
                readingExercise(words(80)), items, ExerciseContentValidator.Phase.PUBLISH);

        assertThat(codes(result)).contains("MCQ_KEYS", "MCQ_DUPLICATE_OPTIONS", "MCQ_ANSWER");
    }

    @Test
    void validatesFillBlankHasExactlyOnePlaceholder() {
        SkillExercise exercise = grammarExercise();
        List<SkillExerciseItem> items = repeatedItems(ExerciseItemType.FILL_BLANK,
                json("{\"sentence\":\"She goes to school.\"}"), null, "goes", "Ngôi thứ ba số ít.");

        ExerciseContentValidationResponse result = validator.validate(
                exercise, items, ExerciseContentValidator.Phase.PUBLISH);

        assertThat(codes(result)).contains("FILL_BLANK_SENTENCE");
    }

    @Test
    void acceptsOrderingWhenExpectedAnswerIsAPermutationOfAllTokens() {
        SkillExercise exercise = grammarExercise();
        List<SkillExerciseItem> items = repeatedItems(ExerciseItemType.ORDERING,
                json("{\"tokens\":[\"usually\",\"I\",\"at\",\"7\",\"get up\"]}"),
                null,
                "I usually get up at 7",
                "Trạng từ tần suất đứng trước động từ thường.");

        ExerciseContentValidationResponse result = validator.validate(
                exercise, items, ExerciseContentValidator.Phase.PUBLISH);

        assertThat(result.valid()).isTrue();
    }

    @Test
    void rejectsMatchingThatDoesNotUseEachSideExactlyOnce() {
        List<SkillExerciseItem> items = new ArrayList<>(multipleChoiceItems(true));
        items.set(0, item((short) 1, ExerciseItemType.MATCHING,
                json("""
                        {"left":[{"key":"1","text":"one"},{"key":"2","text":"two"}],
                         "right":[{"key":"a","text":"A"},{"key":"b","text":"B"}]}
                        """), null, "1-a,2-a", "Ghép đúng từng cặp."));

        ExerciseContentValidationResponse result = validator.validate(
                readingExercise(words(80)), items, ExerciseContentValidator.Phase.PUBLISH);

        assertThat(codes(result)).contains("MATCHING_ANSWER");
    }

    @Test
    void enforcesCefrReadingWordRange() {
        ExerciseContentValidationResponse result = validator.validate(
                readingExercise(words(20)), multipleChoiceItems(true), ExerciseContentValidator.Phase.PUBLISH);

        assertThat(codes(result)).contains("READING_WORD_COUNT");
    }

    @Test
    void requiresMatchingGrammarPointAndRuleSummary() {
        SkillExercise exercise = grammarExercise();
        exercise.setGrammarPoint(null);
        exercise.setPassage(" ");

        ExerciseContentValidationResponse result = validator.validate(
                exercise, repeatedItems(ExerciseItemType.FILL_BLANK,
                        json("{\"sentence\":\"She ___ home.\"}"), null, "goes", "Giải thích."),
                ExerciseContentValidator.Phase.PUBLISH);

        assertThat(codes(result)).contains("GRAMMAR_TARGET", "GRAMMAR_PASSAGE");
    }

    @Test
    void listeningAudioIsRequiredOnlyWhenPublishing() {
        SkillExercise exercise = listeningExercise();
        List<SkillExerciseItem> items = multipleChoiceItems(true);

        ExerciseContentValidationResponse draft = validator.validate(
                exercise, items, ExerciseContentValidator.Phase.DRAFT);
        ExerciseContentValidationResponse publish = validator.validate(
                exercise, items, ExerciseContentValidator.Phase.PUBLISH);

        assertThat(draft.valid()).isTrue();
        assertThat(codes(publish)).contains("LISTENING_AUDIO");
    }

    @Test
    void listeningAudioDurationMustMatchTheProductRange() {
        SkillExercise exercise = listeningExercise();
        exercise.setAudioUrl("https://cdn.example/listening.mp3");
        exercise.setAudioDurationSeconds((short) 12);

        ExerciseContentValidationResponse result = validator.validate(
                exercise, multipleChoiceItems(true), ExerciseContentValidator.Phase.PUBLISH);

        assertThat(codes(result)).contains("LISTENING_AUDIO_DURATION");
    }

    @Test
    void listeningTranscriptMustHaveEnoughWordsForTheSupportedAudioRange() {
        SkillExercise exercise = listeningExercise();
        exercise.setTranscript("A: Hello. B: Hi.");

        ExerciseContentValidationResponse result = validator.validate(
                exercise, multipleChoiceItems(true), ExerciseContentValidator.Phase.DRAFT);

        assertThat(codes(result)).contains("LISTENING_WORD_COUNT");
    }

    @Test
    void mixedDialogueLinesAreRejectedBeforeTts() {
        SkillExercise exercise = listeningExercise();
        exercise.setTranscript("A: Hello there.\n" + "unlabeled words ".repeat(80));

        ExerciseContentValidationResponse result = validator.validate(
                exercise, multipleChoiceItems(true), ExerciseContentValidator.Phase.DRAFT);

        assertThat(codes(result)).contains("LISTENING_DIALOGUE_FORMAT");
    }

    @Test
    void rejectsMetadataOutsideThePersistenceConstraints() {
        SkillExercise exercise = readingExercise(words(80));
        exercise.setTitle("x".repeat(201));
        exercise.setEstimatedMinutes((short) 31);

        ExerciseContentValidationResponse result = validator.validate(
                exercise, multipleChoiceItems(true), ExerciseContentValidator.Phase.DRAFT);

        assertThat(codes(result)).contains("TITLE_TOO_LONG", "ESTIMATED_MINUTES");
    }

    @Test
    void rejectsAiAnswerThatWouldExceedTheDatabaseColumn() {
        List<SkillExerciseItem> items = multipleChoiceItems(true);
        items.getFirst().setExpectedAnswer("x".repeat(501));

        ExerciseContentValidationResponse result = validator.validate(
                readingExercise(words(80)), items, ExerciseContentValidator.Phase.DRAFT);

        assertThat(codes(result)).contains("EXPECTED_ANSWER_TOO_LONG");
    }

    @Test
    void missingExplanationIsWarningForDraftAndErrorForPublish() {
        List<SkillExerciseItem> items = multipleChoiceItems(false);

        ExerciseContentValidationResponse draft = validator.validate(
                readingExercise(words(80)), items, ExerciseContentValidator.Phase.DRAFT);
        ExerciseContentValidationResponse publish = validator.validate(
                readingExercise(words(80)), items, ExerciseContentValidator.Phase.PUBLISH);

        assertThat(draft.valid()).isTrue();
        assertThat(draft.warnings()).extracting(issue -> issue.code()).contains("EXPLANATION_REQUIRED");
        assertThat(codes(publish)).contains("EXPLANATION_REQUIRED");
    }

    @Test
    void listeningDoesNotAcceptNotGivenAnswer() {
        List<SkillExerciseItem> items = repeatedItems(ExerciseItemType.TRUE_FALSE_NG,
                json("{\"statement\":\"The speaker is at home.\"}"), null, "NOT_GIVEN", "Không được nêu.");
        SkillExercise exercise = listeningExercise();
        exercise.setAudioUrl("https://cdn.example/listening.mp3");
        exercise.setAudioDurationSeconds((short) 45);

        ExerciseContentValidationResponse result = validator.validate(
                exercise, items, ExerciseContentValidator.Phase.PUBLISH);

        assertThat(codes(result)).contains("TRUE_FALSE_ANSWER");
    }

    private List<String> codes(ExerciseContentValidationResponse result) {
        return result.errors().stream().map(issue -> issue.code()).toList();
    }

    private SkillExercise readingExercise(String passage) {
        return SkillExercise.builder()
                .skill(PracticeSkill.READING)
                .cefrLevel(CefrLevel.A1)
                .topic(Topic.builder().id((short) 1).isActive(true).build())
                .title("A day at school")
                .passage(passage)
                .estimatedMinutes((short) 5)
                .build();
    }

    private SkillExercise listeningExercise() {
        return SkillExercise.builder()
                .skill(PracticeSkill.LISTENING)
                .cefrLevel(CefrLevel.A1)
                .topic(Topic.builder().id((short) 1).isActive(true).build())
                .title("At the station")
                .transcript("word ".repeat(80))
                .estimatedMinutes((short) 5)
                .build();
    }

    private SkillExercise grammarExercise() {
        return SkillExercise.builder()
                .skill(PracticeSkill.GRAMMAR)
                .cefrLevel(CefrLevel.A1)
                .grammarPoint(GrammarPoint.builder().id((short) 1).cefrLevel(CefrLevel.A1).build())
                .title("Present simple")
                .passage("Dùng hiện tại đơn cho thói quen.")
                .estimatedMinutes((short) 5)
                .build();
    }

    private List<SkillExerciseItem> multipleChoiceItems(boolean explanations) {
        return IntStream.rangeClosed(1, 5)
                .mapToObj(index -> item((short) index, ExerciseItemType.MULTIPLE_CHOICE,
                        json("{\"question\":\"Question " + index + "?\"}"),
                        json("""
                                [{"key":"A","text":"one"},{"key":"B","text":"two"},
                                 {"key":"C","text":"three"},{"key":"D","text":"four"}]
                                """),
                        "A",
                        explanations ? "Đáp án nằm trong ngữ liệu." : null))
                .toList();
    }

    private List<SkillExerciseItem> repeatedItems(
            ExerciseItemType type,
            JsonNode prompt,
            JsonNode options,
            String expected,
            String explanation) {
        return IntStream.rangeClosed(1, 5)
                .mapToObj(index -> item((short) index, type, prompt.deepCopy(), options, expected, explanation))
                .toList();
    }

    private SkillExerciseItem item(
            short position,
            ExerciseItemType type,
            JsonNode prompt,
            JsonNode options,
            String expected,
            String explanation) {
        return SkillExerciseItem.builder()
                .position(position)
                .itemType(type)
                .prompt(prompt)
                .options(options)
                .expectedAnswer(expected)
                .explanationVi(explanation)
                .build();
    }

    private JsonNode json(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private String words(int count) {
        return IntStream.range(0, count).mapToObj(index -> "word").reduce((a, b) -> a + " " + b).orElse("");
    }
}
