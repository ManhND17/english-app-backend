package com.example.english_app.service.practice;

import com.example.english_app.service.audio.AzureTtsService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ListeningSsmlBuilderTest {

    private final ListeningSsmlBuilder builder = new ListeningSsmlBuilder();

    @Test
    void monologueUsesOneVoiceAndEscapesXml() {
        String ssml = builder.build("Tom & Ana read <books> together.");

        assertThat(ssml)
                .contains("<voice name='" + AzureTtsService.VOICE_FEMALE_US + "'>")
                .contains("Tom &amp; Ana read &lt;books&gt; together.")
                .doesNotContain("<break");
    }

    @Test
    void dialogueUsesStableVoicesAndPauseBetweenTurns() {
        String ssml = builder.build("A: It's time to go.\nB: Yes, let's leave.");

        assertThat(ssml)
                .contains("<voice name='" + AzureTtsService.VOICE_MALE_US + "'><prosody rate='-5%'>It&apos;s time to go.<break time='400ms'/></prosody></voice>")
                .contains("<voice name='" + AzureTtsService.VOICE_FEMALE_US + "'><prosody rate='-5%'>Yes, let&apos;s leave.</prosody></voice>")
                .doesNotContain("</voice><break")
                .doesNotContain("<break time='400ms'/></prosody></voice></speak>");
    }

    @Test
    void mixedDialogueFormatIsRejected() {
        assertThat(ListeningSsmlBuilder.isDialogueFormatValid("A: Hello.\nAn unlabeled line."))
                .isFalse();
        assertThatThrownBy(() -> builder.build("A: Hello.\nAn unlabeled line."))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
