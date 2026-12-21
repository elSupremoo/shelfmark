package dev.supreme.shelfmark.source.local;

import java.util.Arrays;
import java.util.List;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Stores a short list of strings in one text column, one value per line. Dublin Core values
 * are single-line once whitespace is collapsed, and a single column keeps the schema the same
 * on H2 and PostgreSQL and lets PostgreSQL index creators and subjects for full-text search.
 */
@Converter
public class StringListConverter implements AttributeConverter<List<String>, String> {

	@Override
	public String convertToDatabaseColumn(List<String> values) {
		if (values == null || values.isEmpty()) {
			return null;
		}
		return String.join("\n", values.stream().map(v -> v.replace('\n', ' ')).toList());
	}

	@Override
	public List<String> convertToEntityAttribute(String column) {
		if (column == null || column.isBlank()) {
			return List.of();
		}
		return Arrays.stream(column.split("\n")).filter(v -> !v.isBlank()).toList();
	}

}
