package dev.supreme.shelfmark.source;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

public enum SourceId {

	LOC("loc"),
	OPEN_LIBRARY("openlibrary"),
	LOCAL("local");

	private final String key;

	SourceId(String key) {
		this.key = key;
	}

	public String key() {
		return this.key;
	}

	public static Optional<SourceId> fromKey(String key) {
		if (key == null) {
			return Optional.empty();
		}
		String normalized = key.trim().toLowerCase(Locale.ROOT);
		return Arrays.stream(values()).filter(id -> id.key.equals(normalized)).findFirst();
	}

	public static String knownKeys() {
		return Arrays.stream(values()).map(SourceId::key).collect(Collectors.joining(", "));
	}

}
