package dev.supreme.shelfmark.source.local;

import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Uses the {@code search_vector} column added by the PostgreSQL-only migration. The column is
 * generated from title (weight A), creators and subjects (B) and description (C), so ranking
 * favours title matches. {@code websearch_to_tsquery} accepts free text, quoted phrases and
 * a leading minus, and never raises a syntax error on user input.
 */
public class PostgresFullTextSearch implements LocalIndexSearch {

	private static final String MATCH = "search_vector @@ websearch_to_tsquery('english', :q)";

	private final NamedParameterJdbcTemplate jdbc;

	public PostgresFullTextSearch(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Hits search(String query, int page, int pageSize) {
		MapSqlParameterSource params = new MapSqlParameterSource().addValue("q", query)
			.addValue("limit", pageSize)
			.addValue("offset", (long) (page - 1) * pageSize);
		Long total = this.jdbc.queryForObject("SELECT count(*) FROM local_record WHERE " + MATCH, params, Long.class);
		List<Long> ids = this.jdbc.queryForList("SELECT id FROM local_record WHERE " + MATCH
				+ " ORDER BY ts_rank(search_vector, websearch_to_tsquery('english', :q)) DESC, id"
				+ " LIMIT :limit OFFSET :offset", params, Long.class);
		return new Hits(ids, total == null ? 0 : total);
	}

	@Override
	public String name() {
		return "postgres-fulltext";
	}

}
