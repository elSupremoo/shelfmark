package dev.supreme.shelfmark.search;

import java.util.List;

import dev.supreme.shelfmark.source.SourceId;

/**
 * One result after de-duplication. Descriptive fields come from the highest-priority source
 * that supplied them; {@link #holdings()} lists every source record that was merged in.
 *
 * @param isbns ISBN-13 forms of every valid ISBN across the merged records
 */
public record MergedRecord(
		String title,
		List<String> authors,
		String publisher,
		Integer year,
		List<String> isbns,
		List<String> subjects,
		String callNumber,
		String format,
		String description,
		List<Holding> holdings) {

	public record Holding(SourceId source, String sourceId, String url) {
	}

}
