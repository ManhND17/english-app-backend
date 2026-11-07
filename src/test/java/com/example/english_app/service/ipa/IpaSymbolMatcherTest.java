package com.example.english_app.service.ipa;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

class IpaSymbolMatcherTest {

    @Test
    void matches_equatesUkDbSymbolsWithAzureUsIpaVariants() {
        assertThat(IpaSymbolMatcher.matches("ɔː", "ɔ")).isTrue();
        assertThat(IpaSymbolMatcher.matches("iː", "i")).isTrue();
        assertThat(IpaSymbolMatcher.matches("uː", "u")).isTrue();
        assertThat(IpaSymbolMatcher.matches("ɑː", "ɑ")).isTrue();
        assertThat(IpaSymbolMatcher.matches("ɜː", "ɝ")).isTrue();
        assertThat(IpaSymbolMatcher.matches("əʊ", "oʊ")).isTrue();
        assertThat(IpaSymbolMatcher.matches("e", "ɛ")).isTrue();
        assertThat(IpaSymbolMatcher.matches("g", "ɡ")).isTrue();
        assertThat(IpaSymbolMatcher.matches("r", "ɹ")).isTrue();
        assertThat(IpaSymbolMatcher.matches("θ", "t")).isFalse();
    }

    @Test
    void findTargetPhonemeScore_handlesDirectAndRhoticSplitDiphthongs() {
        OptionalInt ballScore = IpaSymbolMatcher.findTargetPhonemeScore(
                "ɔː",
                List.of("b", "ɔ", "l"),
                List.of((short) 90, (short) 62, (short) 85)
        );
        assertThat(ballScore).hasValue(62);

        OptionalInt earScore = IpaSymbolMatcher.findTargetPhonemeScore(
                "ɪə",
                List.of("ɪ", "ɹ"),
                List.of((short) 80, (short) 90)
        );
        assertThat(earScore).hasValue(85);

        OptionalInt ukNonRhoticEarScore = IpaSymbolMatcher.findTargetPhonemeScore(
                "ɪə",
                List.of("ɪ", "ɹ"),
                List.of((short) 90, (short) 25)
        );
        assertThat(ukNonRhoticEarScore).hasValue(77);
    }

    @Test
    void buildCorrectionHint_includesRecognizedSubstituteAndVietnameseMouthTip() {
        String hint = IpaSymbolMatcher.buildCorrectionHint("θ", "t", (short) 45, "SUBSTITUTION", null);

        assertThat(hint).contains("Nghe giống âm /t/");
        assertThat(hint).contains("hai hàm răng");
    }
}

