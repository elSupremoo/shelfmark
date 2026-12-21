package dev.supreme.shelfmark.harvest;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStreamException;
import org.springframework.batch.infrastructure.item.ItemStreamReader;

/**
 * Reads records page by page from a ListRecords response, following resumption tokens.
 *
 * <p>Politeness: one request at a time, and a fixed pause before every request after the
 * first. The reader stops at {@code maxRecords} even if the repository has more, and never
 * fetches a page it will not use.
 *
 * <p>Restart: at each chunk commit the reader saves the token that fetched the current page
 * (absent for the first page) and how far into that page it had read. A restarted step
 * fetches that page again and skips the records already written, so nothing is lost if the
 * job fails part-way through a page.
 */
public class OaiPmhItemReader implements ItemStreamReader<OaiRecord> {

	static final String PAGE_TOKEN_KEY = "oai.pageToken";

	static final String OFFSET_KEY = "oai.offset";

	static final String READ_KEY = "oai.read";

	static final String PAGES_KEY = "oai.pages";

	private static final Logger log = LoggerFactory.getLogger(OaiPmhItemReader.class);

	/** Guards against a repository that keeps returning empty pages with fresh tokens. */
	private static final int MAX_EMPTY_PAGES = 5;

	private final OaiPmhClient client;

	private final HarvestRequestParameters parameters;

	private final int maxRecords;

	private final Duration delay;

	private final Sleeper sleeper;

	private List<OaiRecord> page = List.of();

	private String pageToken;

	private String nextToken;

	private int offset;

	private int read;

	private int pagesFetched;

	private boolean started;

	private int skipOnRefetch;

	public OaiPmhItemReader(OaiPmhClient client, HarvestRequestParameters parameters, int maxRecords, Duration delay,
			Sleeper sleeper) {
		this.client = client;
		this.parameters = parameters;
		this.maxRecords = maxRecords;
		this.delay = delay;
		this.sleeper = sleeper;
	}

	@Override
	public void open(ExecutionContext context) {
		if (context.containsKey(OFFSET_KEY)) {
			this.pageToken = context.containsKey(PAGE_TOKEN_KEY) ? context.getString(PAGE_TOKEN_KEY) : null;
			this.skipOnRefetch = context.getInt(OFFSET_KEY);
			this.read = context.getInt(READ_KEY, 0);
			this.pagesFetched = context.getInt(PAGES_KEY, 0);
			log.info("Resuming harvest after {} records (offset {} in the saved page)", this.read, this.skipOnRefetch);
		}
	}

	@Override
	public OaiRecord read() throws Exception {
		if (this.read >= this.maxRecords) {
			return null;
		}
		int emptyPages = 0;
		while (this.offset >= this.page.size()) {
			if (!fetchNextPage()) {
				return null;
			}
			if (this.page.isEmpty() && ++emptyPages > MAX_EMPTY_PAGES) {
				throw new OaiPmhException(null, "Repository returned " + MAX_EMPTY_PAGES + " empty pages in a row");
			}
		}
		this.read++;
		return this.page.get(this.offset++);
	}

	/** Returns false when there is nothing more to fetch. */
	private boolean fetchNextPage() throws InterruptedException {
		String token;
		if (!this.started) {
			token = this.pageToken;
		}
		else if (this.nextToken != null) {
			token = this.nextToken;
		}
		else {
			return false;
		}
		if (this.pagesFetched > 0 || this.started) {
			this.sleeper.sleep(this.delay);
		}
		OaiPage fetched = (token == null) ? this.client.listRecords(this.parameters) : this.client.resume(token);
		this.started = true;
		this.pagesFetched++;
		this.pageToken = token;
		this.nextToken = fetched.hasMore() ? fetched.resumptionToken() : null;
		this.page = fetched.records();
		this.offset = Math.min(this.skipOnRefetch, this.page.size());
		this.skipOnRefetch = 0;
		log.debug("Fetched page {} with {} records (complete list size {})", this.pagesFetched, this.page.size(),
				fetched.completeListSize());
		return true;
	}

	@Override
	public void update(ExecutionContext context) {
		if (!this.started) {
			return;
		}
		if (this.pageToken != null) {
			context.putString(PAGE_TOKEN_KEY, this.pageToken);
		}
		else {
			context.remove(PAGE_TOKEN_KEY);
		}
		context.putInt(OFFSET_KEY, this.offset);
		context.putInt(READ_KEY, this.read);
		context.putInt(PAGES_KEY, this.pagesFetched);
	}

	@Override
	public void close() throws ItemStreamException {
		this.page = List.of();
	}

	int pagesFetched() {
		return this.pagesFetched;
	}

}
