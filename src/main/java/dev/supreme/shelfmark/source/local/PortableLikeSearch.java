package dev.supreme.shelfmark.source.local;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Fallback for databases without PostgreSQL full-text search (H2 in the default profile).
 * Every word must appear somewhere in the title, creators, subjects or description; there is
 * no stemming, and records whose title contains the first word sort first.
 */
public class PortableLikeSearch implements LocalIndexSearch {

	private static final int MAX_TERMS = 8;

	private static final String[] COLUMNS = { "title", "creators", "subjects", "description" };

	private final NamedParameterJdbcTemplate jdbc;

	public PortableLikeSearch(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Hits search(String query, int page, int pageSize) {
		List<String> terms = terms(query);
		if (terms.isEmpty()) {
			return new Hits(List.of(), 0);
		}
		MapSqlParameterSource params = new MapSqlParameterSource();
		List<String> clauses = new ArrayList<>();
		for (int i = 0; i < terms.size(); i++) {
			String name = "t" + i;
			params.addValue(name, "%" + escapeLike(terms.get(i)) + "%");
			List<String> perColumn = new ArrayList<>();
			for (String column : COLUMNS) {
				perColumn.add("LOWER(" + column + ") LIKE :" + name + " ESCAPE '!'");
			}
			clauses.add("(" + String.join(" OR ", perColumn) + ")");
		}
		String where = String.join(" AND ", clauses);
		params.addValue("limit", pageSize).addValue("offset", (long) (page - 1) * pageSize);
		Long total = this.jdbc.queryForObject("SELECT count(*) FROM local_record WHERE " + where, params, Long.class);
		List<Long> ids = this.jdbc.queryForList("SELECT id FROM local_record WHERE " + where
				+ " ORDER BY CASE WHEN LOWER(title) LIKE :t0 ESCAPE '!' THEN 0 ELSE 1 END, id"
				+ " LIMIT :limit OFFSET :offset", params, Long.class);
		return new Hits(ids, total == null ? 0 : total);
	}

	@Override
	public String name() {
		return "portable-like";
	}

	static List<String> terms(String query) {
		List<String> terms = new ArrayList<>();
		for (String word : query.toLowerCase(Locale.ROOT).split("[\\s\"]+")) {
			if (!word.isBlank() && terms.size() < MAX_TERMS) {
				terms.add(word);
			}
		}
		return terms;
	}

	static String escapeLike(String term) {
		return term.replace("!", "!!").replace("%", "!%").replace("_", "!_");
	}

}
