package dev.supreme.shelfmark.source.loc;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.marc4j.marc.Record;
import org.springframework.web.client.RestClient;

import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.RemoteFailures;
import dev.supreme.shelfmark.source.SourceConnector;
import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.SourcePage;
import dev.supreme.shelfmark.source.SourceUnavailableException;

/**
 * Searches the Library of Congress catalog over SRU 1.1 and parses the MARCXML it returns.
 */
public class LocSruConnector implements SourceConnector {

	private static final Pattern LCCN = Pattern.compile("[a-z]{0,3}\\d{6,12}");

	private static final int MAX_TERMS = 12;

	private final RestClient client;

	private final SruResponseParser parser = new SruResponseParser();

	private final MarcRecordMapper mapper = new MarcRecordMapper();

	public LocSruConnector(RestClient client) {
		this.client = client;
	}

	@Override
	public SourceId id() {
		return SourceId.LOC;
	}

	@Override
	public String label() {
		return "Library of Congress";
	}

	@Override
	public SourcePage search(String query, int page, int pageSize) {
		int start = (page - 1) * pageSize + 1;
		SruResponseParser.SruResult result = retrieve(toCql(query), start, pageSize);
		List<BibRecord> records = result.records().stream().map(this.mapper::map).toList();
		return new SourcePage(records, result.numberOfRecords());
	}

	@Override
	public Optional<BibRecord> fetch(String recordId) {
		if (!isValidId(recordId)) {
			return Optional.empty();
		}
		SruResponseParser.SruResult result = retrieve("bath.lccn=\"" + recordId + "\"", 1, 1);
		return result.records().stream().findFirst().map(this.mapper::map);
	}

	@Override
	public boolean isValidId(String recordId) {
		return recordId != null && LCCN.matcher(recordId).matches();
	}

	private SruResponseParser.SruResult retrieve(String cql, int startRecord, int maximumRecords) {
		byte[] body;
		try {
			body = this.client.get()
				.uri(builder -> builder.queryParam("version", "1.1")
					.queryParam("operation", "searchRetrieve")
					.queryParam("query", "{cql}")
					.queryParam("startRecord", startRecord)
					.queryParam("maximumRecords", maximumRecords)
					.queryParam("recordSchema", "marcxml")
					.build(cql))
				.retrieve()
				.body(byte[].class);
		}
		catch (RuntimeException ex) {
			throw RemoteFailures.describe(label(), ex);
		}
		if (body == null || body.length == 0) {
			throw new SourceUnavailableException(label() + " returned an empty response", false, null);
		}
		try {
			return this.parser.parse(body);
		}
		catch (SruResponseParser.SruException ex) {
			throw new SourceUnavailableException(label() + " sent a response that could not be read", false, ex);
		}
	}

	/**
	 * Builds a CQL query that ANDs the user's words together. Each word is quoted and CQL's
	 * special characters are escaped, so input such as {@code title=x or 1=1} is searched as
	 * plain words rather than interpreted as query syntax.
	 */
	static String toCql(String query) {
		String[] words = query.trim().split("\\s+");
		StringBuilder cql = new StringBuilder();
		int used = 0;
		for (String word : words) {
			if (word.isBlank() || used == MAX_TERMS) {
				continue;
			}
			if (used > 0) {
				cql.append(" and ");
			}
			cql.append('"').append(word.replaceAll("([\\\\\"*?^])", "\\\\$1")).append('"');
			used++;
		}
		return cql.toString();
	}

}
