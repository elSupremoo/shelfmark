package dev.supreme.shelfmark.harvest;

import java.util.List;
import java.util.Map;

/**
 * One record from a ListRecords response.
 *
 * @param datestamp the header datestamp exactly as the repository sent it
 * @param dc Dublin Core element values keyed by element name ("title", "creator", ...);
 *     empty for deleted records
 */
public record OaiRecord(String identifier, String datestamp, boolean deleted, List<String> setSpecs,
		Map<String, List<String>> dc) {

	public OaiRecord {
		setSpecs = List.copyOf(setSpecs);
		dc = Map.copyOf(dc);
	}

	public List<String> values(String element) {
		return this.dc.getOrDefault(element, List.of());
	}

}
