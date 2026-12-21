package dev.supreme.shelfmark.harvest;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import dev.supreme.shelfmark.Fixtures;
import dev.supreme.shelfmark.source.local.LocalRecordRepository;

/**
 * Spring Boot's batch runner can start the harvest when the app starts, with job parameters
 * given as command-line arguments in Spring Batch's "name=value,type,identifying" form.
 */
@SpringBootTest(args = { "requestedAt=1,java.lang.Long", "maxRecords=2,java.lang.Long,false" },
		properties = { "spring.batch.job.enabled=true", "spring.batch.job.name=oaiHarvest" })
@ActiveProfiles("test")
class HarvestOnStartupTest {

	@RegisterExtension
	static WireMockExtension oai = WireMockExtension.newInstance()
		.options(wireMockConfig().dynamicPort())
		// The job starts with the application context, before per-test resets would run.
		.resetOnEachTest(false)
		.build();

	@DynamicPropertySource
	static void oaiEndpoint(DynamicPropertyRegistry registry) {
		oai.stubFor(get(urlPathEqualTo("/oai/request"))
			.willReturn(aResponse().withHeader("Content-Type", "text/xml")
				.withBody(Fixtures.read("oai/listrecords-page1.xml"))));
		registry.add("shelfmark.harvest.base-url", () -> oai.baseUrl() + "/oai/request");
	}

	@Autowired
	private LocalRecordRepository records;

	@Test
	void harvestsWithTheGivenParametersWhenTheAppStarts() throws InterruptedException {
		long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
		while (this.records.count() < 2 && System.nanoTime() < deadline) {
			Thread.sleep(50);
		}
		assertThat(this.records.count()).isEqualTo(2);
		assertThat(oai.getAllServeEvents()).hasSize(1);
	}

}
