package dev.supreme.shelfmark.harvest;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;

import dev.supreme.shelfmark.source.local.LocalRecord;
import dev.supreme.shelfmark.source.local.LocalRecordRepository;

/**
 * Upserts harvested records by OAI identifier, which makes re-running a harvest safe: a
 * record seen again is updated in place, never duplicated. Deleted records are removed from
 * the index.
 */
public class LocalRecordWriter implements ItemWriter<HarvestedRecord> {

	private final LocalRecordRepository repository;

	private final Clock clock;

	public LocalRecordWriter(LocalRecordRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	@Override
	public void write(Chunk<? extends HarvestedRecord> chunk) {
		// A repository can list the same identifier twice in one run; the later entry wins.
		Map<String, HarvestedRecord> latest = new LinkedHashMap<>();
		for (HarvestedRecord record : chunk) {
			latest.remove(record.oaiIdentifier());
			latest.put(record.oaiIdentifier(), record);
		}
		List<String> deletions = latest.values()
			.stream()
			.filter(HarvestedRecord::deleted)
			.map(HarvestedRecord::oaiIdentifier)
			.toList();
		if (!deletions.isEmpty()) {
			this.repository.deleteByOaiIdentifierIn(deletions);
		}
		List<HarvestedRecord> upserts = latest.values().stream().filter(r -> !r.deleted()).toList();
		if (upserts.isEmpty()) {
			return;
		}
		Map<String, LocalRecord> existing = this.repository
			.findAllByOaiIdentifierIn(upserts.stream().map(HarvestedRecord::oaiIdentifier).toList())
			.stream()
			.collect(Collectors.toMap(LocalRecord::getOaiIdentifier, Function.identity()));
		Instant now = Instant.now(this.clock);
		List<LocalRecord> toSave = new ArrayList<>(upserts.size());
		for (HarvestedRecord harvested : upserts) {
			LocalRecord record = existing.getOrDefault(harvested.oaiIdentifier(), new LocalRecord(harvested.oaiIdentifier()));
			apply(harvested, record, now);
			toSave.add(record);
		}
		this.repository.saveAll(toSave);
	}

	private static void apply(HarvestedRecord source, LocalRecord target, Instant now) {
		target.setDatestamp(source.datestamp());
		target.setTitle(source.title());
		target.setCreators(source.creators());
		target.setSubjects(source.subjects());
		target.setDescription(source.description());
		target.setPublisher(source.publisher());
		target.setIssued(source.issued());
		target.setIssuedYear(source.issuedYear());
		target.setResourceType(source.resourceType());
		target.setUrl(source.url());
		target.setIsbns(source.isbns());
		target.setSetSpecs(source.setSpecs());
		target.setHarvestedAt(now);
	}

}
