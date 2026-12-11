package com.example.english_app.entity.vocabulary;

import com.example.english_app.entity.enums.PartOfSpeech;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Stored as a comma-separated list, NULL when there is none. A list, not a set: Hibernate compares converted values
 * with equals, and only a list notices that the main part of speech moved to another position.
 */
@Converter
public class PartOfSpeechConverter implements AttributeConverter<List<PartOfSpeech>, String> {

    @Override
    public String convertToDatabaseColumn(List<PartOfSpeech> parts) {
        if (parts == null || parts.isEmpty()) {
            return null;
        }
        return parts.stream().map(Enum::name).collect(Collectors.joining(","));
    }

    /** Unknown names are dropped, not thrown on: one bad cell must not fail every list that contains the row. */
    @Override
    public List<PartOfSpeech> convertToEntityAttribute(String column) {
        return column == null ? new ArrayList<>() : PartOfSpeech.parseList(column);
    }
}
