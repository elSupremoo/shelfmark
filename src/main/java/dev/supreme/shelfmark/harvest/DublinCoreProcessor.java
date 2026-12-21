package dev.supreme.shelfmark.harvest;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.batch.infrastructure.item.ItemProcessor;

import dev.supreme.shelfmark.source.Isbn;
import dev.supreme.shelfmark.source.Text;

/**
 * Maps unqualified Dublin Core to the local index columns. DSpace exposes several
 * {@code dc:date} values (accession and availability timestamps as well as the issue date),
 * so the issue date is taken as the first value that is not a full timestamp. Records with
 * no title are filtered out.
 * <p>
 * OAKTrust's {@code oai_dc} output escapes values twice: a title stored as
 * {@code Texas A&M} arrives as {@code Texas A&amp;amp;M}, and the XML parser's one level of
 * unescaping leaves {@code &amp;} in the text. Every value is therefore decoded once more
 * here, before it is trimmed or truncated.
 */
public class DublinCoreProcessor implements ItemProcessor<OaiRecord, HarvestedRecord> {

	private static final Pattern YEAR = Pattern.compile("\\b(1[5-9]\\d\\d|20\\d\\d)\\b");

	private static final Pattern TIMESTAMP = Pattern.compile("\\d{4}-\\d{2}-\\d{2}T.*");

	@Override
	public HarvestedRecord process(OaiRecord record) {
		if (record.deleted()) {
			return HarvestedRecord.deletion(record.identifier());
		}
		String title = first(values(record, "title"));
		if (title == null) {
			return null;
		}
		String issued = issued(values(record, "date"));
		return new HarvestedRecord(record.identifier(), false, parseDatestamp(record.datestamp()),
				Text.truncate(title, 2000), limit(values(record, "creator"), 15, 200),
				limit(values(record, "subject"), 20, 150), Text.truncate(first(values(record, "description")), 10000),
				Text.truncate(first(values(record, "publisher")), 1000), issued, year(issued),
				Text.truncate(first(values(record, "type")), 255), handleUrl(values(record, "identifier")),
				isbns(values(record, "identifier")), limit(record.setSpecs(), 20, 90));
	}

	static String issued(List<String> dates) {
		for (String date : dates) {
			if (!TIMESTAMP.matcher(date).matches()) {
				return Text.truncate(date, 64);
			}
		}
		return dates.isEmpty() ? null : Text.truncate(dates.get(0), 64);
	}

	static Integer year(String issued) {
		if (issued == null) {
			return null;
		}
		Matcher matcher = YEAR.matcher(issued);
		return matcher.find() ? Integer.valueOf(matcher.group(1)) : null;
	}

	/** Prefers a handle or other http(s) identifier, which is the record's public landing page. */
	static String handleUrl(List<String> identifiers) {
		String fallback = null;
		for (String identifier : identifiers) {
			if (identifier.startsWith("https://hdl.handle.net/") || identifier.startsWith("http://hdl.handle.net/")) {
				return Text.truncate(identifier, 1000);
			}
			if (fallback == null && identifier.matches("https?://\\S+")) {
				fallback = identifier;
			}
		}
		return Text.truncate(fallback, 1000);
	}

	static List<String> isbns(List<String> identifiers) {
		List<String> isbns = new ArrayList<>();
		for (String identifier : identifiers) {
			if (identifier.toLowerCase().contains("isbn") || identifier.matches("[\\dXx\\- ]{10,17}")) {
				Isbn.toIsbn13(identifier).ifPresent(isbns::add);
			}
		}
		return Text.distinct(isbns, 10);
	}

	static Instant parseDatestamp(String datestamp) {
		if (datestamp == null) {
			return null;
		}
		try {
			return datestamp.length() == 10 ? LocalDate.parse(datestamp).atStartOfDay().toInstant(ZoneOffset.UTC)
					: Instant.parse(datestamp);
		}
		catch (DateTimeParseException ex) {
			return null;
		}
	}

	/** The element's values with one more level of character references decoded. */
	static List<String> values(OaiRecord record, String element) {
		List<String> values = new ArrayList<>();
		for (String value : record.values(element)) {
			String decoded = Text.clean(Text.decodeEntities(value));
			if (decoded != null) {
				values.add(decoded);
			}
		}
		return values;
	}

	private static String first(List<String> values) {
		return values.isEmpty() ? null : values.get(0);
	}

	private static List<String> limit(List<String> values, int maxCount, int maxLength) {
		return Text.distinct(values.stream().map(v -> Text.truncate(v, maxLength)).toList(), maxCount);
	}

}
