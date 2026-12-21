package dev.supreme.shelfmark.source;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * Wraps a remote connector with a small in-memory cache. Only successful answers are cached:
 * when the delegate throws, Caffeine stores nothing and the next request tries again.
 */
public final class CachingSourceConnector implements SourceConnector {

	private final SourceConnector delegate;

	private final Cache<SearchKey, SourcePage> searches;

	private final Cache<String, Optional<BibRecord>> records;

	public CachingSourceConnector(SourceConnector delegate, Duration ttl, int maxEntries) {
		this.delegate = delegate;
		this.searches = Caffeine.newBuilder().expireAfterWrite(ttl).maximumSize(maxEntries).build();
		this.records = Caffeine.newBuilder().expireAfterWrite(ttl).maximumSize(maxEntries).build();
	}

	@Override
	public SourceId id() {
		return this.delegate.id();
	}

	@Override
	public String label() {
		return this.delegate.label();
	}

	@Override
	public SourcePage search(String query, int page, int pageSize) {
		SearchKey key = new SearchKey(query.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT), page, pageSize);
		return this.searches.get(key, k -> this.delegate.search(query, page, pageSize));
	}

	@Override
	public Optional<BibRecord> fetch(String recordId) {
		return this.records.get(recordId, this.delegate::fetch);
	}

	@Override
	public boolean isValidId(String recordId) {
		return this.delegate.isValidId(recordId);
	}

	@Override
	public boolean cacheable() {
		return this.delegate.cacheable();
	}

	long cachedSearches() {
		this.searches.cleanUp();
		return this.searches.estimatedSize();
	}

	private record SearchKey(String query, int page, int pageSize) {
	}

}
