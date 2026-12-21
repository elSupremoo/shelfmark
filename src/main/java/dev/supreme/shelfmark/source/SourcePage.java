package dev.supreme.shelfmark.source;

import java.util.List;

/**
 * One page of results from a single source.
 *
 * @param total the number of matches the source reports overall, or -1 when it does not say
 */
public record SourcePage(List<BibRecord> records, long total, String note) {

	public SourcePage {
		records = List.copyOf(records);
	}

	public SourcePage(List<BibRecord> records, long total) {
		this(records, total, null);
	}

}
