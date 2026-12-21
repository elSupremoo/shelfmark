package dev.supreme.shelfmark.harvest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class DublinCoreProcessorTest {

	private final DublinCoreProcessor processor = new DublinCoreProcessor();

	private static OaiRecord record(Map<String, List<String>> dc) {
		return new OaiRecord("oai:oaktrust.library.tamu.edu:1969.1/158184", "2021-05-11T15:01:39Z", false,
				List.of("col_1969.1_129207"), dc);
	}

	@Test
	void mapsDublinCoreAndPicksTheIssueDateOverDspaceTimestamps() {
		Map<String, List<String>> dc = new LinkedHashMap<>();
		dc.put("title", List.of("The Pepper Wreck : a Portuguese Indiaman at the mouth of the Tagus River"));
		dc.put("creator", List.of("Castro, Filipe Vieira de"));
		dc.put("subject", List.of("Major anthropology"));
		dc.put("date", List.of("2016-09-29T21:37:49Z", "2016-09-29T21:37:49Z", "2001-08", "August 2001"));
		dc.put("type", List.of("Thesis", "Text"));
		dc.put("identifier", List.of("https://hdl.handle.net/1969.1/158184"));

		HarvestedRecord harvested = this.processor.process(record(dc));

		assertThat(harvested.deleted()).isFalse();
		assertThat(harvested.issued()).isEqualTo("2001-08");
		assertThat(harvested.issuedYear()).isEqualTo(2001);
		assertThat(harvested.resourceType()).isEqualTo("Thesis");
		assertThat(harvested.url()).isEqualTo("https://hdl.handle.net/1969.1/158184");
		assertThat(harvested.datestamp()).isEqualTo(Instant.parse("2021-05-11T15:01:39Z"));
		assertThat(harvested.creators()).containsExactly("Castro, Filipe Vieira de");
	}

	@Test
	void recordsWithoutATitleAreFiltered() {
		assertThat(this.processor.process(record(Map.of("creator", List.of("Someone"))))).isNull();
	}

	@Test
	void deletedRecordsBecomeDeletions() {
		OaiRecord deleted = new OaiRecord("oai:x:1", "2026-12-21T03:56:02Z", true, List.of(), Map.of());
		assertThat(this.processor.process(deleted).deleted()).isTrue();
	}

	@Test
	void isbnsAreOnlyTakenFromIdentifiersThatLookLikeIsbns() {
		assertThat(DublinCoreProcessor.isbns(List.of("ISBN 0-471-96356-9", "0037-3028", "ESL-IE-85-05-87")))
			.containsExactly("9780471963561");
	}

	@Test
	void dayGranularityDatestampsAreAccepted() {
		assertThat(DublinCoreProcessor.parseDatestamp("2024-03-01")).isEqualTo(Instant.parse("2024-03-01T00:00:00Z"));
		assertThat(DublinCoreProcessor.parseDatestamp("not a date")).isNull();
	}

}
