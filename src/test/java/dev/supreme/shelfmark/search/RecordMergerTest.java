package dev.supreme.shelfmark.search;

import static dev.supreme.shelfmark.source.FakeConnector.record;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.SourceId;

class RecordMergerTest {

	private final RecordMerger merger = new RecordMerger();

	@Test
	void recordsSharingAnIsbnMergeAcrossIsbn10And13() {
		BibRecord loc = record(SourceId.LOC, "00269187", "Data visualization techniques", List.of("Bajaj, Chandrajit"),
				List.of("0471963569"));
		BibRecord openLibrary = record(SourceId.OPEN_LIBRARY, "OL1W", "Data Visualization Techniques",
				List.of("Chandrajit Bajaj"), List.of("978-0-471-96356-1"));

		List<MergedRecord> merged = this.merger.merge(List.of(List.of(loc), List.of(openLibrary)));

		assertThat(merged).hasSize(1);
		assertThat(merged.get(0).holdings()).extracting(MergedRecord.Holding::source)
			.containsExactly(SourceId.LOC, SourceId.OPEN_LIBRARY);
		assertThat(merged.get(0).isbns()).containsExactly("9780471963561");
	}

	@Test
	void withoutAnIsbnTitleAndSurnameDecide() {
		BibRecord loc = record(SourceId.LOC, "1", "Mobile data visualization", List.of("Lee, Bongshin"), List.of());
		BibRecord local = record(SourceId.LOCAL, "7", "Mobile Data Visualization: an overview", List.of("Bongshin Lee"),
				List.of());
		BibRecord other = record(SourceId.OPEN_LIBRARY, "OL2W", "Mobile data visualization", List.of("Ann Smith"),
				List.of());

		List<MergedRecord> merged = this.merger.merge(List.of(List.of(loc), List.of(local), List.of(other)));

		assertThat(merged).hasSize(2);
		assertThat(merged.get(0).holdings()).extracting(MergedRecord.Holding::sourceId).containsExactly("1", "7");
		assertThat(merged.get(1).holdings()).extracting(MergedRecord.Holding::sourceId).containsExactly("OL2W");
	}

	@Test
	void recordsWithoutAuthorsNeverMergeOnTitleAlone() {
		BibRecord a = record(SourceId.LOC, "1", "Annual report", List.of(), List.of());
		BibRecord b = record(SourceId.LOCAL, "2", "Annual report", List.of(), List.of());

		assertThat(this.merger.merge(List.of(List.of(a), List.of(b)))).hasSize(2);
	}

	@Test
	void matchingIsTransitive() {
		// The catalog record has an ISBN; Open Library has the ISBN and the author; the local
		// record only has title and author. All three describe the same book.
		BibRecord loc = record(SourceId.LOC, "1", "Thinking with type", List.of(), List.of("9781616890858"));
		BibRecord openLibrary = record(SourceId.OPEN_LIBRARY, "OL3W", "Thinking with Type", List.of("Ellen Lupton"),
				List.of("1616890851"));
		BibRecord local = record(SourceId.LOCAL, "9", "Thinking with type", List.of("Lupton, Ellen"), List.of());

		List<MergedRecord> merged = this.merger.merge(List.of(List.of(loc), List.of(local), List.of(openLibrary)));

		assertThat(merged).hasSize(1);
		assertThat(merged.get(0).holdings()).hasSize(3);
	}

	@Test
	void catalogFieldsWinAndSubjectsAreUnioned() {
		BibRecord openLibrary = new BibRecord(SourceId.OPEN_LIBRARY, "OL4W", "Data Visualization", List.of("Kieran Healy"),
				"Princeton University Press", 2018, List.of("9780691181622"), List.of("Visual analytics", "R (Computer program language)"),
				"QA76.9.I52 H43 2019", null, null, null);
		BibRecord loc = new BibRecord(SourceId.LOC, "2018946452", "Data visualization: a practical introduction",
				List.of("Healy, Kieran"), "Princeton University Press", 2019, List.of("9780691181622"),
				List.of("Information visualization", "visual analytics"), "QA76.9.I52 H43 2019", "Book", null,
				"https://lccn.loc.gov/2018946452");

		MergedRecord merged = this.merger.merge(List.of(List.of(openLibrary), List.of(loc))).get(0);

		assertThat(merged.title()).isEqualTo("Data visualization: a practical introduction");
		assertThat(merged.year()).isEqualTo(2019);
		assertThat(merged.subjects()).containsExactly("Information visualization", "visual analytics",
				"R (Computer program language)");
	}

	@Test
	void resultsInterleaveByEachSourcesOwnRanking() {
		BibRecord loc1 = record(SourceId.LOC, "l1", "Alpha", List.of("A, One"), List.of());
		BibRecord loc2 = record(SourceId.LOC, "l2", "Beta", List.of("B, Two"), List.of());
		BibRecord ol1 = record(SourceId.OPEN_LIBRARY, "o1", "Gamma", List.of("C Three"), List.of());
		BibRecord ol2 = record(SourceId.OPEN_LIBRARY, "o2", "Delta", List.of("D Four"), List.of());

		List<MergedRecord> merged = this.merger.merge(List.of(List.of(loc1, loc2), List.of(ol1, ol2)));

		assertThat(merged).extracting(MergedRecord::title).containsExactly("Alpha", "Gamma", "Beta", "Delta");
	}

	@Test
	void titleAndSurnameNormalization() {
		assertThat(RecordMerger.normalizeTitle("The Pepper Wreck : a Portuguese Indiaman")).isEqualTo("pepper wreck");
		assertThat(RecordMerger.normalizeTitle("Économie du Québec")).isEqualTo("economie du quebec");
		assertThat(RecordMerger.surname("Healy, Kieran, 1973-")).isEqualTo("healy");
		assertThat(RecordMerger.surname("Kieran Healy")).isEqualTo("healy");
		assertThat(RecordMerger.surname("Martin Luther King Jr.")).isEqualTo("king");
	}

}
