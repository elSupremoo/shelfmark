package dev.supreme.shelfmark.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import dev.supreme.shelfmark.Fixtures;

/** The full search path: real connectors, real HTTP, WireMock standing in for both services. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SearchApiIntegrationTest {

	@RegisterExtension
	static WireMockExtension upstream = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

	@DynamicPropertySource
	static void endpoints(DynamicPropertyRegistry registry) {
		registry.add("shelfmark.sources.loc.base-url", () -> upstream.baseUrl() + "/lcdb");
		registry.add("shelfmark.sources.openlibrary.base-url", upstream::baseUrl);
		registry.add("shelfmark.sources.openlibrary.timeout", () -> "500ms");
	}

	@Autowired
	private MockMvcTester mvc;

	private void stubLoc() {
		upstream.stubFor(get(urlPathEqualTo("/lcdb")).willReturn(aResponse().withHeader("Content-Type", "text/xml")
			.withBody(Fixtures.read("loc/sru-search-data-visualization.xml"))));
	}

	@Test
	void mergesResultsFromEverySource() {
		stubLoc();
		upstream.stubFor(get(urlPathEqualTo("/search.json")).willReturn(aResponse()
			.withHeader("Content-Type", "application/json")
			.withBody(Fixtures.read("openlibrary/search-data-visualization.json"))));

		MvcTestResult result = this.mvc.get().uri("/api/search").param("q", "data visualization").exchange();

		assertThat(result).hasStatusOk();
		// Three catalog records and three Open Library works; the catalog's print and e-book
		// records of "Mobile data visualization" share title and editor, so they merge.
		assertThat(result).bodyJson().extractingPath("$.results.length()").isEqualTo(5);
		assertThat(result).bodyJson().extractingPath("$.results[0].title").isEqualTo("Data visualization techniques");
		assertThat(result).bodyJson().extractingPath("$.results[1].title").isEqualTo("Data Visualization");
		assertThat(result).bodyJson().extractingPath("$.results[2].holdings.length()").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.sources[0].source").isEqualTo("loc");
		assertThat(result).bodyJson().extractingPath("$.sources[0].total").isEqualTo(425);
		assertThat(result).bodyJson().extractingPath("$.sources[1].state").isEqualTo("ok");
		assertThat(result).bodyJson().extractingPath("$.sources[2].source").isEqualTo("local");
		assertThat(result).bodyJson().extractingPath("$.sources[2].message").isEqualTo("No records have been harvested yet.");
	}

	@Test
	void aSlowSourceIsReportedAndTheRestStillReturn() {
		stubLoc();
		upstream.stubFor(get(urlPathEqualTo("/search.json")).willReturn(aResponse().withFixedDelay(1500)
			.withHeader("Content-Type", "application/json")
			.withBody("{\"numFound\":0,\"docs\":[]}")));

		MvcTestResult result = this.mvc.get().uri("/api/search").param("q", "mobile computing").exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.results.length()").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.sources[1].source").isEqualTo("openlibrary");
		assertThat(result).bodyJson().extractingPath("$.sources[1].state").isEqualTo("timeout");
		assertThat(result).bodyJson().extractingPath("$.sources[1].message").isEqualTo("Open Library did not respond in time");
	}

	@Test
	void anErroringSourceIsReportedAndTheRestStillReturn() {
		stubLoc();
		upstream.stubFor(get(urlPathEqualTo("/search.json")).willReturn(aResponse().withStatus(500)));

		MvcTestResult result = this.mvc.get().uri("/api/search").param("q", "information visualization").exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.sources[1].state").isEqualTo("error");
		assertThat(result).bodyJson().extractingPath("$.sources[1].message").isEqualTo("Open Library returned HTTP 500");
	}

	@Test
	void recordDetailComesFromTheNamedSource() {
		upstream.stubFor(get(urlPathEqualTo("/lcdb")).withQueryParam("query", equalTo("bath.lccn=\"00269187\""))
			.willReturn(aResponse().withBody(Fixtures.read("loc/sru-lccn-00269187.xml"))));

		MvcTestResult result = this.mvc.get().uri("/api/records/loc/00269187").exchange();

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.callNumber").isEqualTo("QA76.9.D3 D155916 1999");
		assertThat(result).bodyJson().extractingPath("$.sourceLabel").isEqualTo("Library of Congress");
	}

}
