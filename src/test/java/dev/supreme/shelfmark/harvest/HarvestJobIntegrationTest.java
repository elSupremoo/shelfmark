package dev.supreme.shelfmark.harvest;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import dev.supreme.shelfmark.Fixtures;
import dev.supreme.shelfmark.config.ApiKeyFilter;
import dev.supreme.shelfmark.source.local.LocalRecord;
import dev.supreme.shelfmark.source.local.LocalRecordRepository;
import tools.jackson.databind.json.JsonMapper;

/** Runs the real Spring Batch job against a WireMock OAI-PMH endpoint and an in-memory H2. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HarvestJobIntegrationTest {

	@RegisterExtension
	static WireMockExtension oai = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

	@DynamicPropertySource
	static void oaiEndpoint(DynamicPropertyRegistry registry) {
		registry.add("shelfmark.harvest.base-url", () -> oai.baseUrl() + "/oai/request");
		registry.add("shelfmark.harvest.chunk-size", () -> "2");
	}

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private LocalRecordRepository records;

	@Autowired
	private HarvestService harvestService;

	@Autowired
	private JsonMapper json;

	@BeforeEach
	void emptyIndex() {
		this.records.deleteAll();
	}

	private void stubPages(String page1, String page2) {
		oai.stubFor(get(urlPathEqualTo("/oai/request")).withQueryParam("resumptionToken", absent())
			.willReturn(aResponse().withHeader("Content-Type", "text/xml").withBody(page1)));
		oai.stubFor(get(urlPathEqualTo("/oai/request")).withQueryParam("resumptionToken", equalTo("oai_dc////3"))
			.willReturn(aResponse().withHeader("Content-Type", "text/xml").withBody(page2)));
	}

	private long startHarvest(String body) throws Exception {
		MvcTestResult result = this.mvc.post()
			.uri("/api/admin/harvest")
			.header(ApiKeyFilter.HEADER, "test-key")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
		assertThat(result).hasStatus(HttpStatus.ACCEPTED);
		Map<?, ?> response = this.json.readValue(result.getResponse().getContentAsString(), Map.class);
		return ((Number) response.get("executionId")).longValue();
	}

	private JobExecution awaitFinished(long executionId) throws InterruptedException {
		long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
		while (System.nanoTime() < deadline) {
			JobExecution execution = this.harvestService.find(executionId);
			if (execution != null && !execution.isRunning()) {
				return execution;
			}
			Thread.sleep(50);
		}
		throw new AssertionError("Harvest " + executionId + " did not finish in time");
	}

	@Test
	void harvestsEveryPageAndReportsCounts() throws Exception {
		stubPages(Fixtures.read("oai/listrecords-page1.xml"), Fixtures.read("oai/listrecords-page2.xml"));

		long id = startHarvest("{\"maxRecords\": 100}");
		JobExecution execution = awaitFinished(id);

		assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
		// Four live records; the fifth is a deletion for a record the index never had.
		assertThat(this.records.count()).isEqualTo(4);
		MvcTestResult status = this.mvc.get().uri("/api/admin/harvest/" + id).header(ApiKeyFilter.HEADER, "test-key").exchange();
		assertThat(status).hasStatusOk();
		assertThat(status).bodyJson().extractingPath("$.status").isEqualTo("COMPLETED");
		assertThat(status).bodyJson().extractingPath("$.read").isEqualTo(5);
		assertThat(status).bodyJson().extractingPath("$.written").isEqualTo(5);
		assertThat(status).bodyJson().extractingPath("$.maxRecords").isEqualTo(100);

		LocalRecord pepper = this.records.findAllByOaiIdentifierIn(List.of("oai:oaktrust.library.tamu.edu:1969.1/158184"))
			.get(0);
		assertThat(pepper.getUrl()).isEqualTo("https://hdl.handle.net/1969.1/158184");
		assertThat(pepper.getIssuedYear()).isEqualTo(2001);
		assertThat(pepper.getCreators()).containsExactly("Castro, Filipe Vieira de");
	}

	@Test
	void rerunningIsIdempotentAndAppliesUpdatesAndDeletions() throws Exception {
		String page1 = Fixtures.read("oai/listrecords-page1.xml");
		String page2 = Fixtures.read("oai/listrecords-page2.xml");
		stubPages(page1, page2);
		awaitFinished(startHarvest("{}"));
		Map<String, Long> idsBefore = idsByIdentifier();

		awaitFinished(startHarvest("{}"));
		assertThat(idsByIdentifier()).isEqualTo(idsBefore);

		// The repository revises one title and withdraws another record.
		oai.resetAll();
		stubPages(page1.replace("The Pepper Wreck : a Portuguese Indiaman", "The Pepper Wreck: a Portuguese Indiaman"),
				page2.replace("<record><header><identifier>oai:oaktrust.library.tamu.edu:1969.1/1596922</identifier>",
						"<record><header status=\"deleted\"><identifier>oai:oaktrust.library.tamu.edu:1969.1/1596922</identifier>"));
		assertThat(awaitFinished(startHarvest("{}")).getStatus()).isEqualTo(BatchStatus.COMPLETED);

		Map<String, Long> idsAfter = idsByIdentifier();
		assertThat(idsAfter).hasSize(3).doesNotContainKey("oai:oaktrust.library.tamu.edu:1969.1/1596922");
		assertThat(idsAfter.get("oai:oaktrust.library.tamu.edu:1969.1/158184"))
			.isEqualTo(idsBefore.get("oai:oaktrust.library.tamu.edu:1969.1/158184"));
		assertThat(this.records.findById(idsAfter.get("oai:oaktrust.library.tamu.edu:1969.1/158184")).orElseThrow().getTitle())
			.startsWith("The Pepper Wreck: a Portuguese Indiaman");
	}

	@Test
	void reharvestingReplacesValuesStoredWithEntitiesStillEscaped() throws Exception {
		// A row as harvests stored it before the second level of escaping was decoded.
		LocalRecord stale = new LocalRecord("oai:oaktrust.library.tamu.edu:1969.1/1604055");
		stale.setTitle("Gig &apos;Em Week Open House 2012 Food");
		stale.setSubjects(List.of("Military parades &amp; ceremonies"));
		stale.setPublisher("Texas A &amp; M University. Libraries");
		stale.setHarvestedAt(Instant.parse("2026-12-21T18:13:13Z"));
		Long id = this.records.save(stale).getId();
		oai.stubFor(get(urlPathEqualTo("/oai/request")).withQueryParam("resumptionToken", absent())
			.willReturn(aResponse().withHeader("Content-Type", "text/xml")
				.withBody(Fixtures.read("oai/listrecords-escaped.xml"))));

		assertThat(awaitFinished(startHarvest("{}")).getStatus()).isEqualTo(BatchStatus.COMPLETED);

		assertThat(this.records.count()).isEqualTo(3);
		LocalRecord updated = this.records.findById(id).orElseThrow();
		assertThat(updated.getTitle()).isEqualTo("Gig 'Em Week Open House 2012 Food");
		assertThat(updated.getSubjects()).containsExactly("Military parades & ceremonies");
		assertThat(updated.getPublisher()).isEqualTo("Texas A & M University. Libraries");
		assertThat(this.mvc.get().uri("/api/records/local/" + id).exchange()).hasStatusOk()
			.bodyJson()
			.extractingPath("$.title")
			.isEqualTo("Gig 'Em Week Open House 2012 Food");
	}

	@Test
	void harvestedRecordsAreSearchableThroughTheApi() throws Exception {
		stubPages(Fixtures.read("oai/listrecords-page1.xml"), Fixtures.read("oai/listrecords-page2.xml"));
		awaitFinished(startHarvest("{}"));

		MvcTestResult result = this.mvc.get().uri("/api/search").param("q", "pepper wreck").param("sources", "local").exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.results.length()").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.results[0].holdings[0].source").isEqualTo("local");
		assertThat(result).bodyJson().extractingPath("$.sources[0].state").isEqualTo("ok");

		Long id = this.records.findAllByOaiIdentifierIn(List.of("oai:oaktrust.library.tamu.edu:1969.1/93302")).get(0).getId();
		assertThat(this.mvc.get().uri("/api/records/local/" + id).exchange()).hasStatusOk()
			.bodyJson()
			.extractingPath("$.title")
			.isEqualTo("Development Requirements for Advanced Industrial Heat Pumps");
	}

	@Test
	void anUnreachableRepositoryFailsTheRunWithoutTouchingTheIndex() throws Exception {
		oai.stubFor(get(urlPathEqualTo("/oai/request")).willReturn(aResponse().withStatus(503)));

		JobExecution execution = awaitFinished(startHarvest("{}"));

		assertThat(execution.getStatus()).isEqualTo(BatchStatus.FAILED);
		assertThat(this.records.count()).isZero();
	}

	@Test
	void onlyOneHarvestRunsAtATime() throws Exception {
		oai.stubFor(get(urlPathEqualTo("/oai/request")).willReturn(aResponse().withFixedDelay(1000)
			.withBody(Fixtures.read("oai/no-records-match.xml"))));

		long first = startHarvest("{}");
		assertThat(this.mvc.post().uri("/api/admin/harvest").header(ApiKeyFilter.HEADER, "test-key").exchange())
			.hasStatus(HttpStatus.CONFLICT);
		assertThat(awaitFinished(first).getStatus()).isEqualTo(BatchStatus.COMPLETED);
	}

	private Map<String, Long> idsByIdentifier() {
		return this.records.findAll()
			.stream()
			.collect(java.util.stream.Collectors.toMap(LocalRecord::getOaiIdentifier, LocalRecord::getId));
	}

}
