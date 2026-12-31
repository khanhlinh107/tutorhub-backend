package com.tutorhub.tuition.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.List;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Lessons are only read together with their invoice, so they are stored as JSON instead of in a table. */
@Converter
class InvoiceLessonsConverter implements AttributeConverter<List<InvoiceLesson>, String> {

    private static final JsonMapper MAPPER = JsonMapper.shared();
    private static final TypeReference<List<InvoiceLesson>> TYPE = new TypeReference<>() {
    };

    @Override
    public String convertToDatabaseColumn(List<InvoiceLesson> lessons) {
        return MAPPER.writeValueAsString(lessons);
    }

    @Override
    public List<InvoiceLesson> convertToEntityAttribute(String json) {
        return MAPPER.readValue(json, TYPE);
    }
}
