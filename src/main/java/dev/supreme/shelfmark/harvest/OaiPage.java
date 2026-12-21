package dev.supreme.shelfmark.harvest;

import java.util.List;

/**
 * One ListRecords response.
 *
 * @param resumptionToken token for the next page, or null when this is the last page (the
 *     protocol signals the end with an empty resumptionToken element or no element at all)
 * @param completeListSize the repository's estimate of the full list size, or -1
 */
public record OaiPage(List<OaiRecord> records, String resumptionToken, long completeListSize) {

	public OaiPage {
		records = List.copyOf(records);
	}

	public boolean hasMore() {
		return this.resumptionToken != null && !this.resumptionToken.isBlank();
	}

	public static OaiPage empty() {
		return new OaiPage(List.of(), null, 0);
	}

}
