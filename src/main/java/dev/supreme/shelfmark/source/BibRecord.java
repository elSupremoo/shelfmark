package dev.supreme.shelfmark.source;

import java.util.List;

/**
 * A bibliographic record as one source describes it. Fields a source does not supply are
 * null or empty; nothing is invented to fill them.
 *
 * @param isbns every ISBN the source lists, as given; use {@link Isbn} to compare them
 * @param callNumber Library of Congress classification, when the source has one
 * @param url a stable public link to the record at the source
 */
public record BibRecord(
		SourceId source,
		String sourceId,
		String title,
		List<String> authors,
		String publisher,
		Integer year,
		List<String> isbns,
		List<String> subjects,
		String callNumber,
		String format,
		String description,
		String url) {

	public BibRecord {
		authors = authors == null ? List.of() : List.copyOf(authors);
		isbns = isbns == null ? List.of() : List.copyOf(isbns);
		subjects = subjects == null ? List.of() : List.copyOf(subjects);
	}

}
