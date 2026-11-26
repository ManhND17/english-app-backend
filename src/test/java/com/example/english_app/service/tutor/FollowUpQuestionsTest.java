package com.example.english_app.service.tutor;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FollowUpQuestionsTest {

    private static final String PREVIOUS = "Khi nào dùng present perfect?";

    @Test
    void aShortFollowUpIsSearchedWithTheQuestionBefore() {
        assertThat(FollowUpQuestions.searchQuery("Ví dụ khác?", PREVIOUS)).isEqualTo(PREVIOUS + "\nVí dụ khác?");
        assertThat(FollowUpQuestions.searchQuery("Còn cái thứ hai thì sao, giải thích kỹ giúp mình với",
                PREVIOUS)).startsWith(PREVIOUS);
        assertThat(FollowUpQuestions.searchQuery("Can you give me another example of it please?", PREVIOUS))
                .startsWith(PREVIOUS);
    }

    @Test
    void aQuestionThatStandsOnItsOwnIsSearchedAsWritten() {
        String question = "Phân biệt since và for trong thì hiện tại hoàn thành";

        assertThat(FollowUpQuestions.searchQuery(question, PREVIOUS)).isEqualTo(question);
    }

    @Test
    void theFirstQuestionHasNothingToJoin() {
        assertThat(FollowUpQuestions.searchQuery("Ví dụ khác?", null)).isEqualTo("Ví dụ khác?");
    }
}
