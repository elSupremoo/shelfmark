package dev.supreme.shelfmark.api;

import java.net.URI;

import jakarta.validation.Valid;

import org.springframework.batch.core.job.JobExecution;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.supreme.shelfmark.config.OpenApiConfig;
import dev.supreme.shelfmark.config.ShelfmarkProperties;
import dev.supreme.shelfmark.harvest.HarvestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/admin/harvest")
@Tag(name = "Admin")
@SecurityRequirement(name = OpenApiConfig.API_KEY_SCHEME)
class AdminHarvestController {

	private final HarvestService harvestService;

	private final ShelfmarkProperties.Harvest defaults;

	AdminHarvestController(HarvestService harvestService, ShelfmarkProperties properties) {
		this.harvestService = harvestService;
		this.defaults = properties.harvest();
	}

	@PostMapping
	@Operation(summary = "Start an OAI-PMH harvest into the local index",
			description = "Runs in the background. Returns 202 with the job execution id; poll the Location URL "
					+ "for progress. Only one harvest can run at a time.")
	ResponseEntity<HarvestStatusResponse> start(@Valid @RequestBody(required = false) HarvestRequest request) {
		HarvestRequest effective = request != null ? request : new HarvestRequest(null, null, null, null);
		int maxRecords = effective.maxRecords() != null ? effective.maxRecords() : this.defaults.maxRecords();
		if (maxRecords > this.defaults.maxRecordsLimit()) {
			throw ApiExceptions.of(HttpStatus.BAD_REQUEST, "Too many records requested",
					"maxRecords may be at most %d on this server.".formatted(this.defaults.maxRecordsLimit()));
		}
		String set = effective.set() != null ? effective.set() : this.defaults.set();
		JobExecution execution = this.harvestService.start(set, effective.from(), effective.until(), maxRecords);
		return ResponseEntity.accepted()
			.location(URI.create("/api/admin/harvest/" + execution.getId()))
			.body(HarvestStatusResponse.from(execution));
	}

	@GetMapping("/{executionId}")
	@Operation(summary = "Status and counts for one harvest run")
	HarvestStatusResponse status(@PathVariable long executionId) {
		JobExecution execution = this.harvestService.find(executionId);
		if (execution == null) {
			throw ApiExceptions.of(HttpStatus.NOT_FOUND, "Harvest not found",
					"There is no harvest run with id %d.".formatted(executionId));
		}
		return HarvestStatusResponse.from(execution);
	}

}
