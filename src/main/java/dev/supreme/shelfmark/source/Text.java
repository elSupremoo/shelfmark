package dev.supreme.shelfmark.source;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.web.util.HtmlUtils;

/** Small string helpers shared by the source mappers. */
public final class Text {

	private static final Pattern CHARACTER_REFERENCE = Pattern
		.compile("&(?:#(\\d{1,7})|#[xX]([0-9a-fA-F]{1,6})|([A-Za-z][A-Za-z0-9]{1,31}));");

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
	 * Decodes one level of character references in text that was escaped before it reached
	 * the XML parser: the five XML entities, decimal and hexadecimal references, and the HTML 4
	 * named entities. The pass is single, so {@code &amp;amp;} becomes {@code &amp;}, not
	 * {@code &}. Anything that is not a complete reference ({@code AT&T}, {@code R & D},
	 * {@code &c.}) is left as it is, and so is a reference to a code point that XML does not
	 * allow, such as {@code &#0;}.
	 */
	public static String decodeEntities(String value) {
		if (value == null || value.indexOf('&') < 0) {
			return value;
		}
		Matcher matcher = CHARACTER_REFERENCE.matcher(value);
		StringBuilder decoded = new StringBuilder(value.length());
		while (matcher.find()) {
			String replacement;
			if (matcher.group(1) != null) {
				replacement = codePoint(Integer.parseInt(matcher.group(1)), matcher.group());
			}
			else if (matcher.group(2) != null) {
				replacement = codePoint(Integer.parseInt(matcher.group(2), 16), matcher.group());
			}
			else {
				replacement = namedEntity(matcher.group(3), matcher.group());
			}
			matcher.appendReplacement(decoded, Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(decoded);
		return decoded.toString();
	}

	private static String codePoint(int codePoint, String reference) {
		boolean allowedInXml = codePoint == 0x9 || codePoint == 0xA || codePoint == 0xD
				|| (codePoint >= 0x20 && codePoint <= 0xD7FF) || (codePoint >= 0xE000 && codePoint <= 0xFFFD)
				|| (codePoint >= 0x10000 && codePoint <= 0x10FFFF);
		return allowedInXml ? Character.toString(codePoint) : reference;
	}

	private static String namedEntity(String name, String reference) {
		return switch (name) {
			case "amp" -> "&";
			case "lt" -> "<";
			case "gt" -> ">";
			case "quot" -> "\"";
			case "apos" -> "'";
			// HTML 4 names; an unknown name comes back unchanged.
			default -> HtmlUtils.htmlUnescape(reference);
		};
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
