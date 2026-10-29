package com.example.english_app.service.onboarding;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.QuestionType;
import com.example.english_app.entity.enums.Skill;
import com.example.english_app.entity.question.Question;
import com.example.english_app.exception.AppException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlacementQuestionQualityValidatorTest {

    private final PlacementQuestionQualityValidator validator =
            new PlacementQuestionQualityValidator(new ObjectMapper());

    @Test
    void rejectsKnownPlaceholderQuestion() {
        Question question = multipleChoice(
                "Choose the best word: cat",
                "[\"cat\",\"dog\",\"elephant\",\"fish\"]",
                "cat");

        assertThatThrownBy(() -> validator.validateForActivation(question))
                .isInstanceOf(AppException.class);
    }

    @Test
    void rejectsDummyAndDynamicAudioUrls() {
        assertThat(validator.isTrustedAudioUrl(
                "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3")).isFalse();
        assertThat(validator.isTrustedAudioUrl(
                "https://api.example.com/tts/stream?text=hello")).isFalse();
        assertThat(validator.isTrustedAudioUrl(
                "https://account.blob.core.windows.net/audio/q_1.mp3")).isTrue();
        assertThat(validator.isTrustedAudioUrl(
                "  HTTPS://account.blob.core.windows.net/audio/q_1.mp3  ")).isTrue();
    }

    @Test
    void acceptsReviewedListeningContentBeforeMediaGeneration() {
        Question question = Question.builder()
                .id(10L)
                .cefrLevel(CefrLevel.B1)
                .skill(Skill.LISTENING)
                .questionType(QuestionType.LISTENING)
                .correctAnswer("The manager's train was delayed")
                .contentJson("{\"transcript\":\"Hi Elena, the morning meeting has been moved to two o'clock "
                        + "because our manager's train was delayed. We will still meet in room four.\","
                        + "\"question\":\"Why was the meeting moved?\","
                        + "\"options\":[\"The room was unavailable\",\"The manager's train was delayed\","
                        + "\"Elena requested a later time\",\"The agenda was incomplete\"],"
                        + "\"voice\":\"en-US-AriaNeural\","
                        + "\"publicationStatus\":\"APPROVED_PENDING_AUDIO\"}")
                .build();

        PlacementQuestionQualityValidator.ListeningPrompt prompt =
                validator.validateListeningContent(question);

        assertThat(prompt.voice()).isEqualTo("en-US-AriaNeural");
        assertThat(prompt.transcript()).contains("manager's train was delayed");
        assertThat(validator.isApprovedPendingAudio(question)).isTrue();
    }

    @Test
    void rejectsWordWrappedInSlashesAsFakeIpa() {
        Question question = Question.builder()
                .cefrLevel(CefrLevel.A1)
                .skill(Skill.PRONUNCIATION)
                .questionType(QuestionType.PRONUNCIATION)
                .correctAnswer("cat")
                .contentJson("{\"word\":\"cat\",\"ipaTranscription\":\"/cat/\"}")
                .build();

        assertThatThrownBy(() -> validator.validateForActivation(question))
                .isInstanceOf(AppException.class);
    }

    @Test
    void acceptsLevelAppropriatePronunciationReferenceText() {
        String referenceText = "The weather is warmer today.";
        Question question = Question.builder()
                .cefrLevel(CefrLevel.A2)
                .skill(Skill.PRONUNCIATION)
                .questionType(QuestionType.PRONUNCIATION)
                .correctAnswer(referenceText)
                .contentJson("""
                        {"word":"The weather is warmer today.",
                         "referenceText":"The weather is warmer today.",
                         "ipaTranscription":"/ðə ˈwɛðər ɪz ˈwɔːrmər təˈdeɪ/",
                         "assessmentFocus":"th, r-colored vowels and sentence stress"}
                        """)
                .build();

        validator.validateForActivation(question);
    }

    @Test
    void rejectsSingleWordAsAHighLevelPronunciationSample() {
        Question question = Question.builder()
                .cefrLevel(CefrLevel.C2)
                .skill(Skill.PRONUNCIATION)
                .questionType(QuestionType.PRONUNCIATION)
                .correctAnswer("counterintuitive")
                .contentJson("""
                        {"word":"counterintuitive", "referenceText":"counterintuitive",
                         "ipaTranscription":"/ˌkaʊntərɪnˈtuːətɪv/",
                         "assessmentFocus":"stress"}
                        """)
                .build();

        assertThatThrownBy(() -> validator.validateForActivation(question))
                .isInstanceOf(AppException.class);
    }

    @Test
    void acceptsContextualMultipleChoiceQuestion() {
        Question question = multipleChoice(
                "The evidence was so ___ that the committee reopened the investigation.",
                "[\"compelling\",\"ordinary\",\"temporary\",\"careless\"]",
                "compelling");

        validator.validateForActivation(question);
    }

    private Question multipleChoice(String prompt, String options, String answer) {
        return Question.builder()
                .cefrLevel(CefrLevel.B2)
                .skill(Skill.VOCABULARY)
                .questionType(QuestionType.MULTIPLE_CHOICE)
                .correctAnswer(answer)
                .contentJson("{\"question\":\"" + prompt + "\",\"options\":" + options + "}")
                .placementAudioUrl(null)
                .build();
    }
}
