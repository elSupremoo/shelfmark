package dev.supreme.shelfmark.source.openlibrary;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import dev.supreme.shelfmark.Fixtures;
import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.SourcePage;

class OpenLibraryConnectorTest {

	@RegisterExtension
	static WireMockExtension openLibrary = WireMockExtension.newInstance()
		.options(wireMockConfig().dynamicPort())
		.build();

	private OpenLibraryConnector connector() {
		return new OpenLibraryConnector(Fixtures.localClient(openLibrary.baseUrl(), Duration.ofSeconds(2)));
	}

	@Test
	void searchMapsWorkDocuments() {
		openLibrary.stubFor(get(urlPathEqualTo("/search.json")).willReturn(aResponse()
			.withHeader("Content-Type", "application/json")
			.withBody(Fixtures.read("openlibrary/search-data-visualization.json"))));

		SourcePage page = connector().search("data visualization", 1, 10);

		assertThat(page.total()).isEqualTo(2757);
		assertThat(page.records()).hasSize(3);
		BibRecord healy = page.records().get(0);
		assertThat(healy.source()).isEqualTo(SourceId.OPEN_LIBRARY);
		assertThat(healy.sourceId()).isEqualTo("OL20186906W");
		assertThat(healy.title()).isEqualTo("Data Visualization");
		assertThat(healy.authors()).containsExactly("Kieran Healy");
		assertThat(healy.year()).isEqualTo(2018);
		assertThat(healy.publisher()).isEqualTo("Princeton University Press");
		assertThat(healy.callNumber()).isEqualTo("QA76.9.I52 H43 2019");
		assertThat(healy.url()).isEqualTo("https://openlibrary.org/works/OL20186906W");
		openLibrary.verify(getRequestedFor(urlPathEqualTo("/search.json")).withQueryParam("q", equalTo("data visualization"))
			.withQueryParam("page", equalTo("1"))
			.withQueryParam("limit", equalTo("10"))
			.withQueryParam("fields", equalTo(OpenLibraryConnector.FIELDS)));
	}

	@Test
	void fetchSearchesByWorkKey() {
		openLibrary.stubFor(get(urlPathEqualTo("/search.json")).withQueryParam("q", equalTo("key:/works/OL20186906W"))
			.willReturn(aResponse().withHeader("Content-Type", "application/json")
				.withBody(Fixtures.read("openlibrary/search-key-OL20186906W.json"))));

		assertThat(connector().fetch("OL20186906W"))
			.hasValueSatisfying(r -> assertThat(r.authors()).containsExactly("Kieran Healy"));
		assertThat(connector().fetch("not-a-work")).isEmpty();
	}

	@Test
	void paddedClassNumbersAreShownTheWayLibrariesWriteThem() {
		assertThat(OpenLibraryConnector.denormalizeLcc("QA-0076.90000000.I52 H43 2019")).isEqualTo("QA76.9.I52 H43 2019");
		assertThat(OpenLibraryConnector.denormalizeLcc("QA-0076.62500000")).isEqualTo("QA76.625");
		assertThat(OpenLibraryConnector.denormalizeLcc("P--0093.50000000 E937 2017")).isEqualTo("P93.5 E937 2017");
		assertThat(OpenLibraryConnector.denormalizeLcc("T--0385.00000000.T452 2008")).isEqualTo("T385.T452 2008");
		assertThat(OpenLibraryConnector.denormalizeLcc("not padded")).isEqualTo("not padded");
	}

}
