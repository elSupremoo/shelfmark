package dev.supreme.shelfmark.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import dev.supreme.shelfmark.config.ApiKeyFilter;
import dev.supreme.shelfmark.config.ShelfmarkProperties;
import dev.supreme.shelfmark.harvest.HarvestService;
import dev.supreme.shelfmark.search.MergedRecord;
import dev.supreme.shelfmark.search.SearchResult;
import dev.supreme.shelfmark.search.SearchService;
import dev.supreme.shelfmark.search.SourceStatus;
import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.FakeConnector;
import dev.supreme.shelfmark.source.SourceConnector;
import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.SourceRegistry;
import dev.supreme.shelfmark.source.SourceUnavailableException;

@WebMvcTest
@ActiveProfiles("test")
class ApiControllerTest {

	@TestConfiguration
	@EnableConfigurationProperties(ShelfmarkProperties.class)
	static class Config {

	}

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private SearchService searchService;

	@MockitoBean
	private HarvestService harvestService;

	private SourceConnector loc;

	@BeforeEach
	void registry() {
		this.loc = org.mockito.Mockito.mock(SourceConnector.class);
		given(this.loc.id()).willReturn(SourceId.LOC);
		given(this.loc.label()).willReturn("Library of Congress");
		SourceConnector openLibrary = FakeConnector.returning(SourceId.OPEN_LIBRARY);
		SourceRegistry registry = new SourceRegistry(List.of(this.loc, openLibrary));
		given(this.searchService.registry()).willReturn(registry);
	}

	@Test
	void searchReturnsMergedResultsAndPerSourceStatus() {
		MergedRecord record = new MergedRecord("Data visualization techniques", List.of("Bajaj, Chandrajit"), "Wiley", 1999,
				List.of("9780471963561"), List.of("Computer graphics"), "QA76.9.D3 D155916 1999", "Book", null,
				List.of(new MergedRecord.Holding(SourceId.LOC, "00269187", "https://lccn.loc.gov/00269187")));
		given(this.searchService.search(eq("data visualization"), any(), eq(1))).willReturn(new SearchResult(
				"data visualization", 1, 10, List.of(record),
				List.of(new SourceStatus(SourceId.LOC, "Library of Congress", SourceStatus.State.OK, 1, 425, 120, null),
						new SourceStatus(SourceId.OPEN_LIBRARY, "Open Library", SourceStatus.State.TIMEOUT, 0, -1, 6000,
								"Open Library did not respond in time"))));

		MvcTestResult result = this.mvc.get().uri("/api/search?q= data visualization ").exchange();

		assertThat(result).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON);
		assertThat(result).bodyJson().extractingPath("$.results[0].callNumber").isEqualTo("QA76.9.D3 D155916 1999");
		assertThat(result).bodyJson().extractingPath("$.results[0].holdings[0].path").isEqualTo("/api/records/loc/00269187");
		assertThat(result).bodyJson().extractingPath("$.results[0].holdings[0].sourceLabel").isEqualTo("Library of Congress");
		assertThat(result).bodyJson().extractingPath("$.sources[1].state").isEqualTo("timeout");
		assertThat(result).bodyJson().extractingPath("$.sources[1].total").isNull();
	}

	@Test
	void blankQueryIsAProblemDetail() {
		MvcTestResult result = this.mvc.get().uri("/api/search").param("q", "   ").exchange();

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(400);
		assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Invalid request");
		assertThat(result).bodyJson().extractingPath("$.errors[0].parameter").isEqualTo("q");
	}

	@Test
	void missingQueryOverlongQueryAndBadPagesAreRejected() {
		assertThat(this.mvc.get().uri("/api/search").exchange()).hasStatus(HttpStatus.BAD_REQUEST)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(this.mvc.get().uri("/api/search").param("q", "x".repeat(201)).exchange())
			.hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(this.mvc.get().uri("/api/search?q=maps&page=0").exchange()).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(this.mvc.get().uri("/api/search?q=maps&page=abc").exchange()).hasStatus(HttpStatus.BAD_REQUEST)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void unknownSourceNamesTheKnownOnes() {
		MvcTestResult result = this.mvc.get().uri("/api/search?q=maps&sources=loc,worldcat").exchange();

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Unknown source 'worldcat'. Known sources: loc, openlibrary, local.");
	}

	@Test
	void disabledSourceIsRejected() {
		assertThat(this.mvc.get().uri("/api/search?q=maps&sources=local").exchange()).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.title")
			.isEqualTo("Source disabled");
	}

	@Test
	void recordLookupReturnsTheRecordOr404() {
		given(this.loc.isValidId(any())).willReturn(true);
		given(this.loc.fetch("00269187")).willReturn(Optional.of(new BibRecord(SourceId.LOC, "00269187",
				"Data visualization techniques", List.of(), null, 1999, List.of(), List.of(), null, null, null, null)));
		given(this.loc.fetch("99999999")).willReturn(Optional.empty());

		assertThat(this.mvc.get().uri("/api/records/loc/00269187").exchange()).hasStatusOk()
			.bodyJson()
			.extractingPath("$.title")
			.isEqualTo("Data visualization techniques");
		assertThat(this.mvc.get().uri("/api/records/loc/99999999").exchange()).hasStatus(HttpStatus.NOT_FOUND)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(this.mvc.get().uri("/api/records/worldcat/1").exchange()).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void recordIdsAreValidatedBeforeAnyLookup() {
		given(this.loc.isValidId("abc")).willReturn(false);

		assertThat(this.mvc.get().uri("/api/records/loc/abc").exchange()).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.title")
			.isEqualTo("Invalid record id");
		assertThat(this.mvc.get().uri("/api/records/loc/" + "1".repeat(65)).exchange())
			.hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void upstreamFailuresOnRecordLookupAreGatewayErrors() {
		given(this.loc.isValidId(any())).willReturn(true);
		given(this.loc.fetch("00269187"))
			.willThrow(new SourceUnavailableException("Library of Congress did not respond in time", true, null));

		MvcTestResult result = this.mvc.get().uri("/api/records/loc/00269187").exchange();

		assertThat(result).hasStatus(HttpStatus.GATEWAY_TIMEOUT).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Library of Congress did not respond in time");
	}

	@Test
	void adminEndpointsRequireTheApiKey() {
		MvcTestResult missing = this.mvc.post().uri("/api/admin/harvest").exchange();
		assertThat(missing).hasStatus(HttpStatus.UNAUTHORIZED).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(missing).bodyJson().extractingPath("$.title").isEqualTo("Missing or invalid API key");

		assertThat(this.mvc.get().uri("/api/admin/harvest/1").header(ApiKeyFilter.HEADER, "wrong").exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void startingAHarvestReturns202WithALocation() {
		JobExecution execution = execution(42, new JobParametersBuilder().addLong("maxRecords", 200L, false)
			.addString("set", "col_1969.1_2887", false)
			.toJobParameters());
		given(this.harvestService.start(eq("col_1969.1_2887"), isNull(), isNull(), eq(200))).willReturn(execution);

		MvcTestResult result = this.mvc.post()
			.uri("/api/admin/harvest")
			.header(ApiKeyFilter.HEADER, "test-key")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"set\":\"col_1969.1_2887\"}")
			.exchange();

		assertThat(result).hasStatus(HttpStatus.ACCEPTED).hasHeader("Location", "/api/admin/harvest/42");
		assertThat(result).bodyJson().extractingPath("$.executionId").isEqualTo(42);
		assertThat(result).bodyJson().extractingPath("$.set").isEqualTo("col_1969.1_2887");
	}

	@Test
	void harvestBodyIsValidated() {
		MvcTestResult result = this.mvc.post()
			.uri("/api/admin/harvest")
			.header(ApiKeyFilter.HEADER, "test-key")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"set\":\"bad set!\",\"maxRecords\":0,\"from\":\"2025-02-01\",\"until\":\"2025-01-01\"}")
			.exchange();

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.errors.length()").isEqualTo(3);

		assertThat(this.mvc.post()
			.uri("/api/admin/harvest")
			.header(ApiKeyFilter.HEADER, "test-key")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"from\":\"yesterday\"}")
			.exchange()).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void aSecondHarvestWhileOneRunsIsAConflict() {
		given(this.harvestService.start(any(), any(), any(), anyInt()))
			.willThrow(new HarvestService.HarvestAlreadyRunningException());

		assertThat(this.mvc.post().uri("/api/admin/harvest").header(ApiKeyFilter.HEADER, "test-key").exchange())
			.hasStatus(HttpStatus.CONFLICT)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void harvestStatusIsReportedOr404() {
		JobExecution execution = execution(7, new JobParametersBuilder().addLong("maxRecords", 50L, false)
			.addLocalDate("from", LocalDate.of(2025, 1, 1), false)
			.toJobParameters());
		given(this.harvestService.find(7)).willReturn(execution);

		MvcTestResult found = this.mvc.get().uri("/api/admin/harvest/7").header(ApiKeyFilter.HEADER, "test-key").exchange();
		assertThat(found).hasStatusOk();
		assertThat(found).bodyJson().extractingPath("$.from").isEqualTo("2025-01-01");
		assertThat(found).bodyJson().extractingPath("$.maxRecords").isEqualTo(50);
		verify(this.harvestService).find(7);

		assertThat(this.mvc.get().uri("/api/admin/harvest/8").header(ApiKeyFilter.HEADER, "test-key").exchange())
			.hasStatus(HttpStatus.NOT_FOUND)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	private static JobExecution execution(long id, JobParameters parameters) {
		return new JobExecution(id, new JobInstance(1L, "oaiHarvest"), parameters);
	}

}
