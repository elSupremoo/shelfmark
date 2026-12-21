package dev.supreme.shelfmark.harvest;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.batch.infrastructure.item.ExecutionContext;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import dev.supreme.shelfmark.Fixtures;

class OaiPmhItemReaderTest {

	@RegisterExtension
	static WireMockExtension oai = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

	private final List<Duration> pauses = new ArrayList<>();

	private final Sleeper recordingSleeper = this.pauses::add;

	private OaiPmhClient client;

	@BeforeEach
	void setUp() {
		this.client = new OaiPmhClient(Fixtures.localClient(oai.baseUrl() + "/oai/request", Duration.ofSeconds(2)));
	}

	private void stubTwoPages() {
		oai.stubFor(get(urlPathEqualTo("/oai/request")).withQueryParam("metadataPrefix", equalTo("oai_dc"))
			.withQueryParam("resumptionToken", absent())
			.willReturn(aResponse().withHeader("Content-Type", "text/xml")
				.withBody(Fixtures.read("oai/listrecords-page1.xml"))));
		oai.stubFor(get(urlPathEqualTo("/oai/request")).withQueryParam("resumptionToken", equalTo("oai_dc////3"))
			.willReturn(aResponse().withHeader("Content-Type", "text/xml")
				.withBody(Fixtures.read("oai/listrecords-page2.xml"))));
	}

	private OaiPmhItemReader reader(int maxRecords, String set, LocalDate from, LocalDate until) {
		return new OaiPmhItemReader(this.client, new HarvestRequestParameters("oai_dc", set, from, until), maxRecords,
				Duration.ofSeconds(2), this.recordingSleeper);
	}

	private static List<OaiRecord> readAll(OaiPmhItemReader reader) throws Exception {
		List<OaiRecord> records = new ArrayList<>();
		for (OaiRecord record = reader.read(); record != null; record = reader.read()) {
			records.add(record);
		}
		return records;
	}

	@Test
	void followsResumptionTokensUntilTheTokenIsEmpty() throws Exception {
		stubTwoPages();
		OaiPmhItemReader reader = reader(100, null, null, null);
		reader.open(new ExecutionContext());

		List<OaiRecord> records = readAll(reader);

		assertThat(records).extracting(OaiRecord::identifier)
			.containsExactly("oai:oaktrust.library.tamu.edu:1969.1/158184", "oai:oaktrust.library.tamu.edu:1969.1/93302",
					"oai:oaktrust.library.tamu.edu:1969.1/158140", "oai:oaktrust.library.tamu.edu:1969.1/1596922",
					"oai:oaktrust.library.tamu.edu:1969.1/2001");
		assertThat(records.get(4).deleted()).isTrue();
		assertThat(records.get(0).values("title")).containsExactly(
				"The Pepper Wreck : a Portuguese Indiaman at the mouth of the Tagus River");
		assertThat(records.get(0).setSpecs()).contains("col_1969.1_129207");
		// The token request carries only verb and resumptionToken, as OAI-PMH requires.
		oai.verify(getRequestedFor(urlPathEqualTo("/oai/request")).withQueryParam("resumptionToken", equalTo("oai_dc////3"))
			.withQueryParam("verb", equalTo("ListRecords"))
			.withQueryParam("metadataPrefix", absent()));
		assertThat(reader.pagesFetched()).isEqualTo(2);
	}

	@Test
	void pausesBeforeEveryRequestAfterTheFirst() throws Exception {
		stubTwoPages();
		OaiPmhItemReader reader = reader(100, null, null, null);
		reader.open(new ExecutionContext());

		readAll(reader);

		assertThat(this.pauses).containsExactly(Duration.ofSeconds(2));
	}

	@Test
	void stopsAtTheRecordCapWithoutFetchingAnotherPage() throws Exception {
		stubTwoPages();
		OaiPmhItemReader reader = reader(2, null, null, null);
		reader.open(new ExecutionContext());

		assertThat(readAll(reader)).hasSize(2);
		assertThat(oai.getAllServeEvents()).hasSize(1);
		assertThat(this.pauses).isEmpty();
	}

	@Test
	void firstRequestCarriesSetAndDateRange() throws Exception {
		oai.stubFor(get(urlPathEqualTo("/oai/request"))
			.willReturn(aResponse().withBody(Fixtures.read("oai/no-records-match.xml"))));
		OaiPmhItemReader reader = reader(10, "col_1969.1_999999", LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31));
		reader.open(new ExecutionContext());

		assertThat(reader.read()).isNull();

		oai.verify(getRequestedFor(urlPathEqualTo("/oai/request")).withQueryParam("verb", equalTo("ListRecords"))
			.withQueryParam("metadataPrefix", equalTo("oai_dc"))
			.withQueryParam("set", equalTo("col_1969.1_999999"))
			.withQueryParam("from", equalTo("2024-01-01"))
			.withQueryParam("until", equalTo("2024-12-31")));
	}

	@Test
	void badResumptionTokenFailsTheRead() throws Exception {
		oai.stubFor(get(urlPathEqualTo("/oai/request"))
			.willReturn(aResponse().withBody(Fixtures.read("oai/bad-resumption-token.xml"))));
		OaiPmhItemReader reader = reader(10, null, null, null);
		reader.open(new ExecutionContext());

		assertThatThrownBy(reader::read).isInstanceOfSatisfying(OaiPmhException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("badResumptionToken"));
	}

	@Test
	void savesItsPositionAndResumesMidPageAfterARestart() throws Exception {
		stubTwoPages();
		OaiPmhItemReader first = reader(100, null, null, null);
		ExecutionContext context = new ExecutionContext();
		first.open(context);
		first.read();
		first.read();
		first.read();
		first.read();
		first.update(context);
		first.close();

		assertThat(context.getString(OaiPmhItemReader.PAGE_TOKEN_KEY)).isEqualTo("oai_dc////3");
		assertThat(context.getInt(OaiPmhItemReader.OFFSET_KEY)).isEqualTo(1);
		assertThat(context.getInt(OaiPmhItemReader.READ_KEY)).isEqualTo(4);

		oai.resetRequests();
		OaiPmhItemReader restarted = reader(100, null, null, null);
		restarted.open(context);

		List<OaiRecord> rest = readAll(restarted);

		assertThat(rest).extracting(OaiRecord::identifier).containsExactly("oai:oaktrust.library.tamu.edu:1969.1/2001");
		assertThat(oai.getAllServeEvents()).hasSize(1);
	}

	@Test
	void refusesResponsesWithADoctype() {
		String xxe = "<?xml version=\"1.0\"?><!DOCTYPE r [<!ENTITY x SYSTEM \"file:///etc/hosts\">]>"
				+ "<OAI-PMH xmlns=\"http://www.openarchives.org/OAI/2.0/\"><ListRecords>&x;</ListRecords></OAI-PMH>";
		assertThatThrownBy(() -> this.client.parse(xxe.getBytes())).isInstanceOf(OaiPmhException.class);
	}

}
