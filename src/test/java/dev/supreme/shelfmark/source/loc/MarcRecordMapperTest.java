package dev.supreme.shelfmark.source.loc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.supreme.shelfmark.Fixtures;
import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.SourceId;

class MarcRecordMapperTest {

	private final SruResponseParser parser = new SruResponseParser();

	private final MarcRecordMapper mapper = new MarcRecordMapper();

	private List<BibRecord> searchFixture() {
		SruResponseParser.SruResult result = this.parser.parse(Fixtures.bytes("loc/sru-search-data-visualization.xml"));
		return result.records().stream().map(this.mapper::map).toList();
	}

	@Test
	void readsTotalAndEveryRecordFromTheSruEnvelope() {
		SruResponseParser.SruResult result = this.parser.parse(Fixtures.bytes("loc/sru-search-data-visualization.xml"));
		assertThat(result.numberOfRecords()).isEqualTo(425);
		assertThat(result.records()).hasSize(3);
	}

	@Test
	void mapsCatalogFieldsAndStripsIsbdPunctuation() {
		BibRecord record = searchFixture().get(0);
		assertThat(record.source()).isEqualTo(SourceId.LOC);
		assertThat(record.sourceId()).isEqualTo("00269187");
		assertThat(record.title()).isEqualTo("Data visualization techniques");
		assertThat(record.authors()).containsExactly("Bajaj, Chandrajit");
		assertThat(record.publisher()).isEqualTo("Wiley");
		assertThat(record.year()).isEqualTo(1999);
		assertThat(record.isbns()).containsExactly("0471963569", "9780471963561");
		assertThat(record.subjects()).containsExactly("Database management", "Computer graphics",
				"Information visualization");
		assertThat(record.callNumber()).isEqualTo("QA76.9.D3 D155916 1999");
		assertThat(record.format()).isEqualTo("Book");
		assertThat(record.url()).isEqualTo("https://lccn.loc.gov/00269187");
	}

	@Test
	void prefersRdaPublisherAndIgnoresCanceledIsbns() {
		BibRecord ebook = searchFixture().get(1);
		assertThat(ebook.sourceId()).isEqualTo("2021702139");
		assertThat(ebook.publisher()).isEqualTo("CRC Press");
		assertThat(ebook.year()).isEqualTo(2022);
		// 020 $z holds canceled or invalid ISBNs (here the print editions) and must not be used.
		assertThat(ebook.isbns()).containsExactly("9781000522808");
		assertThat(ebook.authors()).containsExactly("Lee, Bongshin");
		assertThat(ebook.description()).startsWith("\"Mobile Data Visualization is about");
	}

	@Test
	void callNumberWithoutItemPartIsClassOnly() {
		List<BibRecord> records = searchFixture();
		assertThat(records.get(1).callNumber()).isEqualTo("QA76.9.I52");
		assertThat(records.get(2).callNumber()).isEqualTo("QA76.9.I52 M63 2022");
	}

	@Test
	void emptyResultHasNoRecords() {
		SruResponseParser.SruResult result = this.parser.parse(Fixtures.bytes("loc/sru-no-records.xml"));
		assertThat(result.numberOfRecords()).isZero();
		assertThat(result.records()).isEmpty();
	}

	@Test
	void diagnosticsBecomeErrors() {
		assertThatThrownBy(() -> this.parser.parse(Fixtures.bytes("loc/sru-diagnostic.xml")))
			.isInstanceOf(SruResponseParser.SruException.class)
			.hasMessageContaining("Query syntax error");
	}

	@Test
	void refusesDocumentsWithADoctype() {
		String xxe = """
				<?xml version="1.0"?>
				<!DOCTYPE r [<!ENTITY x SYSTEM "file:///etc/passwd">]>
				<zs:searchRetrieveResponse xmlns:zs="http://www.loc.gov/zing/srw/"><zs:numberOfRecords>&x;</zs:numberOfRecords></zs:searchRetrieveResponse>
				""";
		assertThatThrownBy(() -> this.parser.parse(xxe.getBytes(StandardCharsets.UTF_8)))
			.isInstanceOf(SruResponseParser.SruException.class);
	}

}
