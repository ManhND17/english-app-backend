package com.example.english_app.entity.enums;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Part of speech of a vocabulary entry; a word may have several, the main one first. */
public enum PartOfSpeech {
    NOUN,
    VERB,
    MODAL_VERB,
    PHRASAL_VERB,
    ADJECTIVE,
    ADVERB,
    PRONOUN,
    PREPOSITION,
    CONJUNCTION,
    DETERMINER,
    INTERJECTION,
    NUMERAL,
    PHRASE;

    /** Names used by CEFR-J, Wiktionary and the AI, besides the enum names themselves. */
    private static final Map<String, PartOfSpeech> ALIASES = Map.ofEntries(
            Map.entry("be-verb", VERB),
            Map.entry("do-verb", VERB),
            Map.entry("have-verb", VERB),
            Map.entry("modal auxiliary", MODAL_VERB),
            Map.entry("modal", MODAL_VERB),
            Map.entry("phrasal-verb", PHRASAL_VERB),
            Map.entry("adj", ADJECTIVE),
            Map.entry("adv", ADVERB),
            Map.entry("pron", PRONOUN),
            Map.entry("prep", PREPOSITION),
            Map.entry("conj", CONJUNCTION),
            Map.entry("det", DETERMINER),
            Map.entry("article", DETERMINER),
            Map.entry("intj", INTERJECTION),
            Map.entry("interj", INTERJECTION),
            Map.entry("number", NUMERAL),
            Map.entry("num", NUMERAL));

    public static Optional<PartOfSpeech> fromAlias(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String key = text.strip().toLowerCase(Locale.ROOT).replace('_', ' ');
        if (key.isEmpty()) {
            return Optional.empty();
        }
        for (PartOfSpeech value : values()) {
            if (value.name().toLowerCase(Locale.ROOT).replace('_', ' ').equals(key)) {
                return Optional.of(value);
            }
        }
        PartOfSpeech alias = ALIASES.get(key);
        if (alias != null) {
            return Optional.of(alias);
        }
        return key.contains("verb") ? Optional.of(VERB) : Optional.empty();
    }

    /** Splits a comma or semicolon separated text; names it does not know are dropped, repeats kept once. */
    public static List<PartOfSpeech> parseList(String text) {
        if (text == null || text.isBlank()) {
            return new ArrayList<>();
        }
        LinkedHashSet<PartOfSpeech> parsed = new LinkedHashSet<>();
        for (String token : text.split("[,;]")) {
            fromAlias(token).ifPresent(parsed::add);
        }
        return new ArrayList<>(parsed);
    }
}
