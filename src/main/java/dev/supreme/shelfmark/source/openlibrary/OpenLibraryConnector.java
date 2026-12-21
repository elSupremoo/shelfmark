package dev.supreme.shelfmark.source.openlibrary;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.web.client.RestClient;

import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.RemoteFailures;
import dev.supreme.shelfmark.source.SourceConnector;
import dev.supreme.shelfmark.source.SourceId;
import dev.supreme.shelfmark.source.SourcePage;
import dev.supreme.shelfmark.source.SourceUnavailableException;
import dev.supreme.shelfmark.source.Text;

/** Searches Open Library's public search API, which returns one document per work. */
public class OpenLibraryConnector implements SourceConnector {

	static final String FIELDS = "key,title,subtitle,author_name,first_publish_year,publisher,isbn,subject,lcc";

	private static final Pattern WORK_ID = Pattern.compile("OL\\d{1,12}W");

	/**
	 * Open Library stores LC classes in a sortable padded form: "QA-0076.90000000.I52 H43 2019",
	 * with the class letters padded by dashes ("P--0093.50000000 E937 2017").
	 */
	private static final Pattern PADDED_LCC = Pattern.compile("([A-Z]{1,3})-+0*(\\d+)(?:\\.(\\d*?)0*)?(?=[.\\s]|$)(.*)");

	private final RestClient client;

	public OpenLibraryConnector(RestClient client) {
		this.client = client;
	}

	@Override
	public SourceId id() {
		return SourceId.OPEN_LIBRARY;
	}

	@Override
	public String label() {
		return "Open Library";
	}

	@Override
	public SourcePage search(String query, int page, int pageSize) {
		OpenLibrarySearchResponse response = call(query, page, pageSize);
		List<BibRecord> records = response.docs() == null ? List.of()
				: response.docs().stream().map(OpenLibraryConnector::toRecord).toList();
		return new SourcePage(records, response.numFound());
	}

	@Override
	public Optional<BibRecord> fetch(String recordId) {
		if (!isValidId(recordId)) {
			return Optional.empty();
		}
		OpenLibrarySearchResponse response = call("key:/works/" + recordId, 1, 1);
		return response.docs() == null ? Optional.empty()
				: response.docs().stream().findFirst().map(OpenLibraryConnector::toRecord);
	}

	@Override
	public boolean isValidId(String recordId) {
		return recordId != null && WORK_ID.matcher(recordId).matches();
	}

	private OpenLibrarySearchResponse call(String query, int page, int pageSize) {
		OpenLibrarySearchResponse response;
		try {
			response = this.client.get()
				.uri(builder -> builder.path("/search.json")
					.queryParam("q", "{q}")
					.queryParam("page", page)
					.queryParam("limit", pageSize)
					.queryParam("fields", FIELDS)
					.build(query))
				.retrieve()
				.body(OpenLibrarySearchResponse.class);
		}
		catch (RuntimeException ex) {
			throw RemoteFailures.describe(label(), ex);
		}
		if (response == null) {
			throw new SourceUnavailableException(label() + " returned an empty response", false, null);
		}
		return response;
	}

	static BibRecord toRecord(OpenLibrarySearchResponse.Doc doc) {
		String id = doc.key() == null ? null : doc.key().replaceFirst("^/works/", "");
		String title = Text.clean(doc.title());
		String subtitle = Text.clean(doc.subtitle());
		if (title != null && subtitle != null) {
			title = title + ": " + subtitle;
		}
		String publisher = doc.publisher() == null || doc.publisher().isEmpty() ? null : Text.clean(doc.publisher().get(0));
		String callNumber = doc.lcc() == null || doc.lcc().isEmpty() ? null : denormalizeLcc(doc.lcc().get(0));
		return new BibRecord(SourceId.OPEN_LIBRARY, id, title, Text.distinct(orEmpty(doc.authorName()), 10), publisher,
				doc.firstPublishYear(), Text.distinct(orEmpty(doc.isbn()), 50), Text.distinct(orEmpty(doc.subject()), 12),
				callNumber, null, null, id == null ? null : "https://openlibrary.org/works/" + id);
	}

	/** "QA-0076.90000000.I52 H43 2019" becomes "QA76.9.I52 H43 2019". */
	static String denormalizeLcc(String padded) {
		if (padded == null) {
			return null;
		}
		Matcher matcher = PADDED_LCC.matcher(padded.trim());
		if (!matcher.matches()) {
			return Text.clean(padded);
		}
		StringBuilder out = new StringBuilder(matcher.group(1)).append(matcher.group(2));
		String decimals = matcher.group(3);
		if (decimals != null && !decimals.isEmpty()) {
			out.append('.').append(decimals);
		}
		out.append(matcher.group(4));
		return Text.clean(out.toString());
	}

	private static List<String> orEmpty(List<String> values) {
		return values == null ? List.of() : values;
	}

}
