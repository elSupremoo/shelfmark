package dev.supreme.shelfmark.source;

import java.util.Optional;

/**
 * A searchable source of bibliographic records. Implementations throw
 * {@link SourceUnavailableException} when the upstream service fails; callers decide how to
 * degrade.
 */
public interface SourceConnector {

	SourceId id();

	String label();

	SourcePage search(String query, int page, int pageSize);

	Optional<BibRecord> fetch(String recordId);

	/** Whether {@code recordId} has the shape of an identifier this source issues. */
	boolean isValidId(String recordId);

	/** Remote sources are cached; the local index is not, so a harvest shows up at once. */
	default boolean cacheable() {
		return true;
	}

}
