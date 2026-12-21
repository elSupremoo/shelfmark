package dev.supreme.shelfmark.harvest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import dev.supreme.shelfmark.Fixtures;

class DublinCoreProcessorTest {

	private final DublinCoreProcessor processor = new DublinCoreProcessor();

	private static OaiRecord record(Map<String, List<String>> dc) {
		return new OaiRecord("oai:oaktrust.library.tamu.edu:1969.1/158184", "2021-05-11T15:01:39Z", false,
				List.of("col_1969.1_129207"), dc);
	}

	private List<HarvestedRecord> harvestedFromEscapedFixture() {
		OaiPmhClient client = new OaiPmhClient(RestClient.create());
		return client.parse(Fixtures.bytes("oai/listrecords-escaped.xml"))
			.records()
			.stream()
			.map(this.processor::process)
			.toList();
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
	void doublyEscapedValuesAreStoredWithTheRealCharacters() {
		List<HarvestedRecord> harvested = harvestedFromEscapedFixture();

		HarvestedRecord gigEm = harvested.get(0);
		assertThat(gigEm.title()).isEqualTo("Gig 'Em Week Open House 2012 Food");
		assertThat(gigEm.subjects()).containsExactly("Military parades & ceremonies");
		assertThat(gigEm.publisher()).isEqualTo("Texas A & M University. Libraries");

		HarvestedRecord friends = harvested.get(1);
		assertThat(friends.title()).isEqualTo("2025 Annual Meeting of the Friends of the Texas A&M University Libraries");
		assertThat(friends.creators()).containsExactly("O'Brien, Tom\u00E1s");
		assertThat(friends.subjects()).containsExactly("Q&A");
		assertThat(friends.description()).isEqualTo("The \"85 Millionth Volume\" program \u2013 markup such as <b> was "
				+ "removed, and the caf\u00E9 menu \uD83D\uDCDA stayed. Write &amp; for & in HTML.");
	}

	@Test
	void valuesEscapedOnlyOnceAreLeftAsTheParserReadThem() {
		HarvestedRecord harvested = harvestedFromEscapedFixture().get(2);

		assertThat(harvested.title()).isEqualTo("Gig 'Em, \"AT&T\" <2012> caf\u00E9 notes");
		assertThat(harvested.subjects()).containsExactly("R & D");
		assertThat(harvested.description()).isEqualTo("Lists of tools, parts &c. for the Aggie band.");
	}

	@Test
	void decodedWhitespaceIsCollapsedAndBlankValuesAreDropped() {
		Map<String, List<String>> dc = new LinkedHashMap<>();
		dc.put("title", List.of("&#32;", "Bonfire&#10;&#10;1999"));
		dc.put("creator", List.of("&#9;"));

		HarvestedRecord harvested = this.processor.process(record(dc));

		assertThat(harvested.title()).isEqualTo("Bonfire 1999");
		assertThat(harvested.creators()).isEmpty();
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
