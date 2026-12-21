package dev.supreme.shelfmark.source.openlibrary;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The subset of Open Library's {@code /search.json} response that shelfmark reads. */
@JsonIgnoreProperties(ignoreUnknown = true)
record OpenLibrarySearchResponse(@JsonProperty("numFound") long numFound, List<Doc> docs) {

	@JsonIgnoreProperties(ignoreUnknown = true)
	record Doc(
			String key,
			String title,
			String subtitle,
			@JsonProperty("author_name") List<String> authorName,
			@JsonProperty("first_publish_year") Integer firstPublishYear,
			List<String> publisher,
			List<String> isbn,
			List<String> subject,
			List<String> lcc) {
	}

}
