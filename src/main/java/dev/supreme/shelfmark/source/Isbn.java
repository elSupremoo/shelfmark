package dev.supreme.shelfmark.source;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ISBN parsing and normalization. Catalog data often carries qualifiers after the number
 * ("0471963569 (cloth)") and mixes ISBN-10 with ISBN-13, so comparisons go through
 * {@link #toIsbn13(String)}.
 */
public final class Isbn {

	private static final Pattern CANDIDATE = Pattern.compile("(97[89][\\d\\- ]{10,14}|\\d[\\d\\- ]{8,11}[\\dXx])");

	private Isbn() {
	}

	/** Returns the ISBN-13 form of the first valid ISBN found in {@code raw}. */
	public static Optional<String> toIsbn13(String raw) {
		if (raw == null || raw.isBlank()) {
			return Optional.empty();
		}
		Matcher matcher = CANDIDATE.matcher(raw);
		while (matcher.find()) {
			String digits = matcher.group(1).replaceAll("[\\- ]", "").toUpperCase();
			if (digits.length() == 13 && isValid13(digits)) {
				return Optional.of(digits);
			}
			if (digits.length() == 10 && isValid10(digits)) {
				return Optional.of(convert10To13(digits));
			}
		}
		return Optional.empty();
	}

	static boolean isValid10(String isbn) {
		if (!isbn.matches("\\d{9}[\\dX]")) {
			return false;
		}
		int sum = 0;
		for (int i = 0; i < 10; i++) {
			char c = isbn.charAt(i);
			int value = (c == 'X') ? 10 : c - '0';
			sum += value * (10 - i);
		}
		return sum % 11 == 0;
	}

	static boolean isValid13(String isbn) {
		if (!isbn.matches("97[89]\\d{10}")) {
			return false;
		}
		return checkDigit13(isbn.substring(0, 12)) == isbn.charAt(12) - '0';
	}

	static String convert10To13(String isbn10) {
		String stem = "978" + isbn10.substring(0, 9);
		return stem + checkDigit13(stem);
	}

	private static int checkDigit13(String first12) {
		int sum = 0;
		for (int i = 0; i < 12; i++) {
			int digit = first12.charAt(i) - '0';
			sum += (i % 2 == 0) ? digit : digit * 3;
		}
		return (10 - sum % 10) % 10;
	}

}
