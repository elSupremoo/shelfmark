package dev.supreme.shelfmark.api;

import java.util.List;

import dev.supreme.shelfmark.search.MergedRecord;
import dev.supreme.shelfmark.search.SearchResult;
import dev.supreme.shelfmark.search.SourceStatus;

public record SearchResponse(String query, int page, int pageSize, List<ResultItem> results,
		List<SourceStatusItem> sources) {

	public record ResultItem(String title, List<String> authors, String publisher, Integer year, List<String> isbns,
			List<String> subjects, String callNumber, String format, String description, List<HoldingItem> holdings) {
	}

	/**
	 * @param path the record's path in this API, for the detail view
	 */
	public record HoldingItem(String source, String sourceLabel, String id, String url, String path) {
	}

	/**
	 * @param state {@code ok}, {@code timeout} or {@code error}
	 */
	public record SourceStatusItem(String source, String label, String state, int returned, Long total,
			long elapsedMillis, String message) {
	}

	static SearchResponse from(SearchResult result, java.util.function.Function<String, String> labelFor) {
		List<ResultItem> items = result.records().stream().map(r -> toItem(r, labelFor)).toList();
		List<SourceStatusItem> statuses = result.sources().stream().map(SearchResponse::toStatus).toList();
		return new SearchResponse(result.query(), result.page(), result.pageSize(), items, statuses);
	}

	private static ResultItem toItem(MergedRecord record, java.util.function.Function<String, String> labelFor) {
		List<HoldingItem> holdings = record.holdings()
			.stream()
			.map(h -> new HoldingItem(h.source().key(), labelFor.apply(h.source().key()), h.sourceId(), h.url(),
					h.sourceId() == null ? null : "/api/records/" + h.source().key() + "/" + h.sourceId()))
			.toList();
		return new ResultItem(record.title(), record.authors(), record.publisher(), record.year(), record.isbns(),
				record.subjects(), record.callNumber(), record.format(), record.description(), holdings);
	}

	private static SourceStatusItem toStatus(SourceStatus status) {
		return new SourceStatusItem(status.source().key(), status.label(),
				status.state().name().toLowerCase(java.util.Locale.ROOT), status.returned(),
				status.total() < 0 ? null : status.total(), status.elapsedMillis(), status.message());
	}

}
