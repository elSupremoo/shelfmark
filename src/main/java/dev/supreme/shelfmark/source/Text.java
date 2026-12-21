package dev.supreme.shelfmark.source;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Small string helpers shared by the source mappers. */
public final class Text {

	private Text() {
	}

	/** Collapses whitespace and returns null for blank input. */
	public static String clean(String value) {
		if (value == null) {
			return null;
		}
		String collapsed = value.replaceAll("\\s+", " ").trim();
		return collapsed.isEmpty() ? null : collapsed;
	}

	/**
	 * Removes the ISBD punctuation that MARC cataloging leaves at the end of subfields
	 * ("Data visualization /", "Wiley,", "Healy, Kieran,"). A trailing period is kept when it
	 * ends an initial or an abbreviation such as "Inc." or "J.".
	 */
	public static String trimIsbd(String value) {
		String cleaned = clean(value);
		if (cleaned == null) {
			return null;
		}
		String result = cleaned.replaceAll("[\\s]*[/:;,=]+$", "").trim();
		if (result.endsWith(".") && !result.matches(".*(\\b\\p{Lu}|\\b(Inc|Ltd|Co|Corp|etc|Jr|Sr|ed|eds))\\.$")) {
			result = result.substring(0, result.length() - 1).trim();
		}
		return result.isEmpty() ? null : result;
	}

	/** Lowercase ASCII-folded form used for matching, never for display. */
	public static String fold(String value) {
		if (value == null) {
			return "";
		}
		String decomposed = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
		return decomposed.toLowerCase(Locale.ROOT);
	}

	/** Removes blanks and case-insensitive duplicates, keeping the first spelling seen. */
	public static List<String> distinct(Iterable<String> values, int limit) {
		Map<String, String> seen = new LinkedHashMap<>();
		for (String value : values) {
			String cleaned = clean(value);
			if (cleaned != null) {
				seen.putIfAbsent(fold(cleaned), cleaned);
			}
			if (seen.size() >= limit) {
				break;
			}
		}
		return new ArrayList<>(seen.values());
	}

	public static String truncate(String value, int maxLength) {
		if (value == null || value.length() <= maxLength) {
			return value;
		}
		return value.substring(0, maxLength - 1).trim() + "\u2026";
	}

}
