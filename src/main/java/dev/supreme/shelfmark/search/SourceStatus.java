package dev.supreme.shelfmark.search;

import dev.supreme.shelfmark.source.SourceId;

/**
 * How one source fared during a search.
 *
 * @param returned records this source contributed to the page before merging
 * @param total matches the source reports overall, or -1 when unknown
 * @param message a short explanation for the user when the state is not {@code OK}, or a
 *     note such as "No records have been harvested yet."
 */
public record SourceStatus(SourceId source, String label, State state, int returned, long total, long elapsedMillis,
		String message) {

	public enum State {

		OK, TIMEOUT, ERROR

	}

}
