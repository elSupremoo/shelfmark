package dev.supreme.shelfmark.source.loc;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import dev.supreme.shelfmark.Fixtures;
import dev.supreme.shelfmark.source.SourcePage;
import dev.supreme.shelfmark.source.SourceUnavailableException;

class LocSruConnectorTest {

	@RegisterExtension
	static WireMockExtension loc = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

	private LocSruConnector connector(Duration timeout) {
		return new LocSruConnector(Fixtures.localClient(loc.baseUrl() + "/lcdb", timeout));
	}

	@Test
	void searchSendsAnSruRequestAndMapsMarcRecords() {
		loc.stubFor(get(urlPathEqualTo("/lcdb")).willReturn(aResponse().withHeader("Content-Type", "text/xml")
			.withBody(Fixtures.read("loc/sru-search-data-visualization.xml"))));

		SourcePage page = connector(Duration.ofSeconds(2)).search("data visualization", 2, 10);

		assertThat(page.total()).isEqualTo(425);
		assertThat(page.records()).extracting(r -> r.sourceId()).containsExactly("00269187", "2021702139", "2021037816");
		loc.verify(getRequestedFor(urlPathEqualTo("/lcdb")).withQueryParam("operation", equalTo("searchRetrieve"))
			.withQueryParam("version", equalTo("1.1"))
			.withQueryParam("recordSchema", equalTo("marcxml"))
			.withQueryParam("query", equalTo("\"data\" and \"visualization\""))
			.withQueryParam("startRecord", equalTo("11"))
			.withQueryParam("maximumRecords", equalTo("10")));
	}

	@Test
	void fetchLooksUpOneRecordByLccn() {
		loc.stubFor(get(urlPathEqualTo("/lcdb")).withQueryParam("query", equalTo("bath.lccn=\"00269187\""))
			.willReturn(aResponse().withBody(Fixtures.read("loc/sru-lccn-00269187.xml"))));

		assertThat(connector(Duration.ofSeconds(2)).fetch("00269187"))
			.hasValueSatisfying(r -> assertThat(r.title()).isEqualTo("Data visualization techniques"));
	}

	@Test
	void malformedIdsNeverReachTheServer() {
		assertThat(connector(Duration.ofSeconds(2)).fetch("1\" or \"1")).isEmpty();
		assertThat(loc.getAllServeEvents()).isEmpty();
	}

	@Test
	void slowResponsesAreReportedAsTimeouts() {
		loc.stubFor(get(urlPathEqualTo("/lcdb")).willReturn(aResponse().withFixedDelay(1500)
			.withBody(Fixtures.read("loc/sru-no-records.xml"))));

		assertThatThrownBy(() -> connector(Duration.ofMillis(300)).search("maps", 1, 10))
			.isInstanceOfSatisfying(SourceUnavailableException.class, ex -> assertThat(ex.isTimeout()).isTrue())
			.hasMessage("Library of Congress did not respond in time");
	}

	@Test
	void serverErrorsAndDiagnosticsAreReportedAsUnavailable() {
		loc.stubFor(get(urlPathEqualTo("/lcdb")).willReturn(aResponse().withStatus(503)));
		assertThatThrownBy(() -> connector(Duration.ofSeconds(2)).search("maps", 1, 10))
			.isInstanceOfSatisfying(SourceUnavailableException.class, ex -> assertThat(ex.isTimeout()).isFalse())
			.hasMessage("Library of Congress returned HTTP 503");

		loc.stubFor(get(urlPathEqualTo("/lcdb")).willReturn(aResponse().withBody(Fixtures.read("loc/sru-diagnostic.xml"))));
		assertThatThrownBy(() -> connector(Duration.ofSeconds(2)).search("maps", 1, 10))
			.isInstanceOf(SourceUnavailableException.class);
	}

	@Test
	void userInputIsQuotedAndEscapedInCql() {
		assertThat(LocSruConnector.toCql("  title=x  or 1=1 ")).isEqualTo("\"title=x\" and \"or\" and \"1=1\"");
		assertThat(LocSruConnector.toCql("say \"hi\" wild*")).isEqualTo("\"say\" and \"\\\"hi\\\"\" and \"wild\\*\"");
	}

}
