package com.example.english_app.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextUtilsTest {

    @Test
    void blankCoversNullEmptyAndWhitespace() {
        assertThat(TextUtils.isBlank(null)).isTrue();
        assertThat(TextUtils.isBlank("  ")).isTrue();
        assertThat(TextUtils.isBlank("a")).isFalse();
    }

    @Test
    void normalizeIgnoresCaseExtraSpacesAndCurlyQuotes() {
        assertThat(TextUtils.normalize("  Don’t   Stop ")).isEqualTo("don't stop");
        assertThat(TextUtils.normalize(null)).isEmpty();
    }
}
