package com.example.english_app.entity.vocabulary;

import com.example.english_app.entity.enums.VocabularyQualityFlag;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Stored as a comma-separated list, NULL when there is none, so JPQL can find unflagged words with IS NULL. */
@Converter
public class VocabularyQualityFlagsConverter implements AttributeConverter<Set<VocabularyQualityFlag>, String> {

    @Override
    public String convertToDatabaseColumn(Set<VocabularyQualityFlag> flags) {
        if (flags == null || flags.isEmpty()) {
            return null;
        }
        return EnumSet.copyOf(flags).stream().map(Enum::name).collect(Collectors.joining(","));
    }

    @Override
    public Set<VocabularyQualityFlag> convertToEntityAttribute(String column) {
        if (column == null || column.isBlank()) {
            return EnumSet.noneOf(VocabularyQualityFlag.class);
        }
        return Arrays.stream(column.split(","))
                .map(String::strip)
                .map(VocabularyQualityFlag::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(VocabularyQualityFlag.class)));
    }
}
