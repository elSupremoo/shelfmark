package dev.supreme.shelfmark.search;

import java.util.List;

public record SearchResult(String query, int page, int pageSize, List<MergedRecord> records,
		List<SourceStatus> sources) {

}
