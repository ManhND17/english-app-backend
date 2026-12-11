package com.example.english_app.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.english_app.entity.enums.PartOfSpeech;
import com.example.english_app.entity.vocabulary.PartOfSpeechConverter;
import java.util.List;
import org.junit.jupiter.api.Test;

class PartOfSpeechTest {

    @Test
    void parseListMapsAliasesKeepsOrderAndDropsUnknown() {
        assertThat(PartOfSpeech.parseList("be-verb, noun; xyz, NOUN"))
                .containsExactly(PartOfSpeech.VERB, PartOfSpeech.NOUN);
        assertThat(PartOfSpeech.parseList("modal auxiliary")).containsExactly(PartOfSpeech.MODAL_VERB);
        assertThat(PartOfSpeech.parseList(null)).isEmpty();
    }

    @Test
    void converterRoundTripsInOrderAndWritesNullWhenEmpty() {
        PartOfSpeechConverter converter = new PartOfSpeechConverter();
        String db = converter.convertToDatabaseColumn(List.of(PartOfSpeech.VERB, PartOfSpeech.NOUN));
        assertThat(db).isEqualTo("VERB,NOUN");
        assertThat(converter.convertToEntityAttribute(db)).containsExactly(PartOfSpeech.VERB, PartOfSpeech.NOUN);
        assertThat(converter.convertToDatabaseColumn(List.of())).isNull();
        assertThat(converter.convertToEntityAttribute("BOGUS")).isEmpty();
    }
}
