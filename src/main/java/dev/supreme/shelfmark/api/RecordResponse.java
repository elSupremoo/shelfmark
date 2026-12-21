package dev.supreme.shelfmark.api;

import java.util.List;

import dev.supreme.shelfmark.source.BibRecord;

public record RecordResponse(String source, String sourceLabel, String id, String title, List<String> authors,
		String publisher, Integer year, List<String> isbns, List<String> subjects, String callNumber, String format,
		String description, String url) {

	static RecordResponse from(BibRecord record, String sourceLabel) {
		return new RecordResponse(record.source().key(), sourceLabel, record.sourceId(), record.title(),
				record.authors(), record.publisher(), record.year(), record.isbns(), record.subjects(),
				record.callNumber(), record.format(), record.description(), record.url());
	}

}
