package dev.supreme.shelfmark.harvest;

import java.time.Instant;
import java.util.List;

/**
 * A harvested record ready to be written to the local index. Deleted records carry only
 * their identifier.
 */
public record HarvestedRecord(String oaiIdentifier, boolean deleted, Instant datestamp, String title,
		List<String> creators, List<String> subjects, String description, String publisher, String issued,
		Integer issuedYear, String resourceType, String url, List<String> isbns, List<String> setSpecs) {

	static HarvestedRecord deletion(String oaiIdentifier) {
		return new HarvestedRecord(oaiIdentifier, true, null, null, List.of(), List.of(), null, null, null, null, null,
				null, List.of(), List.of());
	}

}
