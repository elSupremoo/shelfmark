package dev.supreme.shelfmark.api;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import dev.supreme.shelfmark.search.SearchService;
import dev.supreme.shelfmark.source.SourceConnector;
import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.SourceRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api")
@Tag(name = "Search")
class SearchController {

	static final int MAX_QUERY_LENGTH = 200;

	private final SearchService searchService;

	SearchController(SearchService searchService) {
		this.searchService = searchService;
	}

	@GetMapping("/search")
	@Operation(summary = "Search the selected sources and merge the results",
			description = "Each source is asked for its page of results in parallel. A source that fails or "
					+ "times out is reported in `sources` and the rest are still returned.")
	SearchResponse search(
			@Parameter(description = "Free-text query") @RequestParam @NotBlank @Size(max = MAX_QUERY_LENGTH) String q,
			@Parameter(description = "Comma-separated source keys (loc, openlibrary, local); all enabled sources when omitted")
			@RequestParam(required = false) @Size(max = 10) List<@Size(max = 32) String> sources,
			@Parameter(description = "1-based page number") @RequestParam(defaultValue = "1") @Min(1) @Max(20) int page) {
		Collection<SourceConnector> selected = resolve(sources, this.searchService.registry());
		SourceRegistry registry = this.searchService.registry();
		return SearchResponse.from(this.searchService.search(q.trim(), selected, page),
				key -> SourceId.fromKey(key).flatMap(registry::find).map(SourceConnector::label).orElse(key));
	}

	static Collection<SourceConnector> resolve(List<String> keys, SourceRegistry registry) {
		if (keys == null || keys.stream().allMatch(String::isBlank)) {
			return registry.all();
		}
		Set<SourceId> ids = new LinkedHashSet<>();
		for (String key : keys) {
			if (key.isBlank()) {
				continue;
			}
			SourceId id = SourceId.fromKey(key)
				.orElseThrow(() -> ApiExceptions.of(HttpStatus.BAD_REQUEST, "Unknown source",
						"Unknown source '%s'. Known sources: %s.".formatted(key, SourceId.knownKeys())));
			if (!registry.isEnabled(id)) {
				throw ApiExceptions.of(HttpStatus.BAD_REQUEST, "Source disabled",
						"Source '%s' is disabled on this server.".formatted(id.key()));
			}
			ids.add(id);
		}
		List<SourceConnector> selected = new ArrayList<>();
		for (SourceConnector connector : registry.all()) {
			if (ids.contains(connector.id())) {
				selected.add(connector);
			}
		}
		return selected;
	}

}
