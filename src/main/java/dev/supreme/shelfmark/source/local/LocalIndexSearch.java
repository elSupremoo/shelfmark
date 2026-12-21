package dev.supreme.shelfmark.source.local;

import java.util.List;

/** Finds matching record ids in the local index, best match first. */
public interface LocalIndexSearch {

	Hits search(String query, int page, int pageSize);

	/** Short name shown in logs and the README, e.g. "postgres-fulltext". */
	String name();

	record Hits(List<Long> ids, long total) {
	}

}
