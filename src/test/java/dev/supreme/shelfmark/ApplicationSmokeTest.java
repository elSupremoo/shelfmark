package dev.supreme.shelfmark;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import dev.supreme.shelfmark.source.local.LocalIndexSearch;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApplicationSmokeTest {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private LocalIndexSearch localIndexSearch;

	@Test
	void flywayMigratesH2AndTheLikeFallbackIsSelected() {
		assertThat(this.localIndexSearch.name()).isEqualTo("portable-like");
	}

	@Test
	void openApiDescribesTheApiAndTheAdminKey() {
		assertThat(this.mvc.get().uri("/v3/api-docs").exchange()).hasStatusOk()
			.bodyText()
			.contains("/api/search", "/api/records/{source}/{id}", "/api/admin/harvest", "X-API-Key");
	}

	@Test
	void healthIsUp() {
		assertThat(this.mvc.get().uri("/actuator/health").exchange()).hasStatusOk().bodyJson()
			.extractingPath("$.status")
			.isEqualTo("UP");
	}

	@Test
	void unknownApiPathsAreProblemDetails() {
		assertThat(this.mvc.get().uri("/api/nope").exchange()).hasStatus(HttpStatus.NOT_FOUND)
			.bodyJson()
			.extractingPath("$.status")
			.isEqualTo(404);
	}

}
