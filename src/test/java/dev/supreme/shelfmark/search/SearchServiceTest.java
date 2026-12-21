package dev.supreme.shelfmark.search;

import static dev.supreme.shelfmark.source.FakeConnector.record;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.supreme.shelfmark.search.SourceStatus.State;
import dev.supreme.shelfmark.source.FakeConnector;
import dev.supreme.shelfmark.source.SourceConnector;
import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.SourceRegistry;
import dev.supreme.shelfmark.source.SourceUnavailableException;

class SearchServiceTest {

	private SearchService service;

	private SearchService serviceWith(Duration deadline, SourceConnector... connectors) {
		this.service = new SearchService(new SourceRegistry(List.of(connectors)), new RecordMerger(), 10, deadline);
		return this.service;
	}

	@AfterEach
	void shutDown() {
		if (this.service != null) {
			this.service.destroy();
		}
	}

	@Test
	void oneFailingSourceStillReturnsTheOthers() {
		FakeConnector loc = FakeConnector.returning(SourceId.LOC,
				record(SourceId.LOC, "1", "Maps of Texas", List.of("Doe, Jane"), List.of()));
		FakeConnector openLibrary = FakeConnector.failing(SourceId.OPEN_LIBRARY,
				new SourceUnavailableException("Open Library returned HTTP 503", false, null));
		SearchService search = serviceWith(Duration.ofSeconds(2), loc, openLibrary);

		SearchResult result = search.search("maps", search.registry().all(), 1);

		assertThat(result.records()).hasSize(1);
		assertThat(result.sources()).extracting(SourceStatus::state).containsExactly(State.OK, State.ERROR);
		assertThat(result.sources().get(1).message()).isEqualTo("Open Library returned HTTP 503");
	}

	@Test
	void aSourcePastTheDeadlineIsReportedAsTimedOut() {
		FakeConnector loc = FakeConnector.slow(SourceId.LOC, Duration.ofSeconds(3));
		FakeConnector local = FakeConnector.returning(SourceId.LOCAL,
				record(SourceId.LOCAL, "5", "Rodeo-Livestock Show", List.of(), List.of()));
		SearchService search = serviceWith(Duration.ofMillis(300), loc, local);

		long started = System.nanoTime();
		SearchResult result = search.search("rodeo", search.registry().all(), 1);
		long elapsedMillis = (System.nanoTime() - started) / 1_000_000;

		assertThat(elapsedMillis).isLessThan(2000);
		assertThat(result.sources()).extracting(SourceStatus::state).containsExactly(State.TIMEOUT, State.OK);
		assertThat(result.sources().get(0).message()).isEqualTo("Library of Congress did not respond in time");
		assertThat(result.records()).extracting(MergedRecord::title).containsExactly("Rodeo-Livestock Show");
	}

	@Test
	void unexpectedExceptionsAreContainedWithAGenericMessage() {
		FakeConnector broken = FakeConnector.failing(SourceId.LOC, new IllegalStateException("NPE somewhere"));
		SearchService search = serviceWith(Duration.ofSeconds(1), broken);

		SourceStatus status = search.search("x", search.registry().all(), 1).sources().get(0);

		assertThat(status.state()).isEqualTo(State.ERROR);
		assertThat(status.message()).isEqualTo("Library of Congress could not be searched").doesNotContain("NPE");
	}

}
