package dev.supreme.shelfmark.api;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.supreme.shelfmark.search.SearchService;
import dev.supreme.shelfmark.source.SourceConnector;
import dev.supreme.shelfmark.source.SourceId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/records")
@Tag(name = "Records")
class RecordController {

	private final SearchService searchService;

	RecordController(SearchService searchService) {
		this.searchService = searchService;
	}

	@GetMapping("/{source}/{id}")
	@Operation(summary = "Fetch one record from one source",
			description = "Ids are the source's own: an LCCN for loc, a work id such as OL20186906W for "
					+ "openlibrary, and the numeric index id for local.")
	RecordResponse record(@PathVariable @Size(max = 32) String source,
			@PathVariable @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9._\\-]+") String id) {
		SourceConnector connector = SourceId.fromKey(source)
			.flatMap(this.searchService.registry()::find)
			.orElseThrow(() -> ApiExceptions.of(HttpStatus.NOT_FOUND, "Unknown source",
					"No enabled source is called '%s'. Known sources: %s.".formatted(source, SourceId.knownKeys())));
		if (!connector.isValidId(id)) {
			throw ApiExceptions.of(HttpStatus.BAD_REQUEST, "Invalid record id",
					"'%s' is not a valid %s record id.".formatted(id, connector.label()));
		}
		return connector.fetch(id)
			.map(record -> RecordResponse.from(record, connector.label()))
			.orElseThrow(() -> ApiExceptions.of(HttpStatus.NOT_FOUND, "Record not found",
					"%s has no record with id '%s'.".formatted(connector.label(), id)));
	}

}
