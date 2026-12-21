package dev.supreme.shelfmark;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.SourcePage;
import dev.supreme.shelfmark.source.SourceRegistry;
import dev.supreme.shelfmark.source.local.LocalIndexSearch;
import dev.supreme.shelfmark.source.local.LocalRecord;
import dev.supreme.shelfmark.source.local.LocalRecordRepository;

/**
 * Runs the Flyway migrations against a real PostgreSQL and exercises full-text search.
 * Skipped, not failed, when no Docker daemon is reachable.
 */
@SpringBootTest
@ActiveProfiles({ "test", "postgres" })
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
class PostgresIntegrationTest {

	@Autowired
	private LocalIndexSearch localIndexSearch;

	@Autowired
	private LocalRecordRepository records;

	@Autowired
	private SourceRegistry registry;

	@Test
	void fullTextSearchStemsAndRanksTitleMatchesFirst() {
		this.records.save(record("oai:oaktrust.library.tamu.edu:1969.1/158184",
				"The Pepper Wreck : a Portuguese Indiaman at the mouth of the Tagus River", List.of("Major anthropology")));
		this.records.save(record("oai:oaktrust.library.tamu.edu:1969.1/93302",
				"Development Requirements for Advanced Industrial Heat Pumps", List.of("Industrial Heat Pumps")));
		this.records.save(record("oai:oaktrust.library.tamu.edu:1969.1/1",
				"Field notes", List.of("Shipwrecks", "Pepper trade")));

		assertThat(this.localIndexSearch.name()).isEqualTo("postgres-fulltext");
		SourcePage wrecks = this.registry.find(SourceId.LOCAL).orElseThrow().search("wrecks", 1, 10);
		assertThat(wrecks.records()).extracting(r -> r.title()).first().asString().startsWith("The Pepper Wreck");
		SourcePage pumps = this.registry.find(SourceId.LOCAL).orElseThrow().search("heat pump", 1, 10);
		assertThat(pumps.records()).hasSize(1);
		SourcePage pepper = this.registry.find(SourceId.LOCAL).orElseThrow().search("pepper", 1, 10);
		assertThat(pepper.records()).extracting(r -> r.title())
			.containsExactly("The Pepper Wreck : a Portuguese Indiaman at the mouth of the Tagus River", "Field notes");
	}

	private static LocalRecord record(String identifier, String title, List<String> subjects) {
		LocalRecord record = new LocalRecord(identifier);
		record.setTitle(title);
		record.setSubjects(subjects);
		record.setHarvestedAt(Instant.now());
		return record;
	}

}
