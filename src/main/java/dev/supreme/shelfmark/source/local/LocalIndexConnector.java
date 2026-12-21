package dev.supreme.shelfmark.source.local;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.SourceConnector;
import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.SourcePage;

/** Searches records harvested into the local database. */
public class LocalIndexConnector implements SourceConnector {

	private final LocalRecordRepository repository;

	private final LocalIndexSearch search;

	private final String label;

	public LocalIndexConnector(LocalRecordRepository repository, LocalIndexSearch search, String label) {
		this.repository = repository;
		this.search = search;
		this.label = label;
	}

	@Override
	public SourceId id() {
		return SourceId.LOCAL;
	}

	@Override
	public String label() {
		return this.label;
	}

	@Override
	public SourcePage search(String query, int page, int pageSize) {
		LocalIndexSearch.Hits hits = this.search.search(query, page, pageSize);
		if (hits.ids().isEmpty()) {
			String note = this.repository.count() == 0 ? "No records have been harvested yet." : null;
			return new SourcePage(List.of(), hits.total(), note);
		}
		Map<Long, LocalRecord> byId = this.repository.findAllById(hits.ids())
			.stream()
			.collect(Collectors.toMap(LocalRecord::getId, Function.identity()));
		List<BibRecord> records = hits.ids()
			.stream()
			.map(byId::get)
			.filter(Objects::nonNull)
			.map(LocalIndexConnector::toRecord)
			.toList();
		return new SourcePage(records, hits.total());
	}

	@Override
	public Optional<BibRecord> fetch(String recordId) {
		if (!isValidId(recordId)) {
			return Optional.empty();
		}
		return this.repository.findById(Long.valueOf(recordId)).map(LocalIndexConnector::toRecord);
	}

	@Override
	public boolean isValidId(String recordId) {
		return recordId != null && recordId.matches("\\d{1,18}");
	}

	@Override
	public boolean cacheable() {
		return false;
	}

	public String searchStrategy() {
		return this.search.name();
	}

	static BibRecord toRecord(LocalRecord record) {
		return new BibRecord(SourceId.LOCAL, String.valueOf(record.getId()), record.getTitle(), record.getCreators(),
				record.getPublisher(), record.getIssuedYear(), record.getIsbns(), record.getSubjects(), null,
				record.getResourceType(), record.getDescription(), record.getUrl());
	}

}
