package com.example.english_app.service.speaking;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReplySentencesTest {

    @Test void sentencesComeOutOnceEachAsTheReplyStreams() {
        var sentences = new ReplySentences();
        List<String> read = new ArrayList<>();
        read.addAll(sentences.completed("Sure, one chee"));
        read.addAll(sentences.completed("Sure, one cheeseburger coming up. Anyth"));
        read.addAll(sentences.completed("Sure, one cheeseburger coming up. Anything else for you? "));
        read.addAll(sentences.completed("Sure, one cheeseburger coming up. Anything else for you? We also have"));

        assertThat(read).containsExactly("Sure, one cheeseburger coming up.", "Anything else for you?");
        assertThat(sentences.rest(null)).isEqualTo("We also have");
    }

    @Test void aSentenceEndNeedsTheNextWordToStart() {
        var sentences = new ReplySentences();
        // "3." may be "3.5": not a sentence end until whitespace follows.
        assertThat(sentences.completed("The burger costs 3.")).isEmpty();
        assertThat(sentences.completed("The burger costs 3.5 dollars today. ")).containsExactly("The burger costs 3.5 dollars today.");
    }

    @Test void veryShortPiecesStayWithTheNextSentence() {
        var sentences = new ReplySentences();
        assertThat(sentences.completed("OK. Mr. Brown will be with you shortly. "))
                .containsExactly("OK. Mr. Brown will be with you shortly.");
    }

    @Test void closingQuotesStayWithTheirSentence() {
        var sentences = new ReplySentences();
        assertThat(sentences.completed("He said \"Welcome to Burger Town!\" Then he smiled. "))
                .containsExactly("He said \"Welcome to Burger Town!\"", "Then he smiled.");
    }

    @Test void aReplyThatWasNotStreamedIsReadWhole() {
        assertThat(new ReplySentences().rest("Anything else for you today?")).isEqualTo("Anything else for you today?");
    }

    @Test void theTailComesFromTheFinalReplyWhenTheLastUpdateStoppedShort() {
        var sentences = new ReplySentences();
        assertThat(sentences.completed("Sure, one cheeseburger coming up. Any")).containsExactly("Sure, one cheeseburger coming up.");
        assertThat(sentences.rest("Sure, one cheeseburger coming up. Anything else?")).isEqualTo("Anything else?");
    }

    @Test void aReplyWithoutSentenceEndIsAllRest() {
        var sentences = new ReplySentences();
        assertThat(sentences.completed("Sure thing")).isEmpty();
        assertThat(sentences.rest(null)).isEqualTo("Sure thing");
    }
}
