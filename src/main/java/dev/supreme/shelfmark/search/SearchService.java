package dev.supreme.shelfmark.search;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;

import dev.supreme.shelfmark.source.BibRecord;
import dev.supreme.shelfmark.source.SourceConnector;
import dev.supreme.shelfmark.source.SourcePage;
import dev.supreme.shelfmark.source.SourceRegistry;
import dev.supreme.shelfmark.source.SourceUnavailableException;
import dev.supreme.shelfmark.search.SourceStatus.State;

/**
 * Sends a query to every selected source at once and merges what comes back. A source that
 * fails or misses the deadline is reported in the per-source status list and the others are
 * returned as usual; a search never fails because one source did.
 */
public class SearchService implements DisposableBean {

	private static final Logger log = LoggerFactory.getLogger(SearchService.class);

	private final SourceRegistry registry;

	private final RecordMerger merger;

	private final int pageSize;

	private final Duration deadline;

	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	public SearchService(SourceRegistry registry, RecordMerger merger, int pageSize, Duration deadline) {
		this.registry = registry;
		this.merger = merger;
		this.pageSize = pageSize;
		this.deadline = deadline;
	}

	public SearchResult search(String query, Collection<SourceConnector> connectors, int page) {
		Map<SourceConnector, CompletableFuture<Timed>> pending = new LinkedHashMap<>();
		long started = System.nanoTime();
		for (SourceConnector connector : connectors) {
			pending.put(connector, CompletableFuture.supplyAsync(() -> {
				long sourceStarted = System.nanoTime();
				SourcePage result = connector.search(query, page, this.pageSize);
				return new Timed(result, elapsedMillis(sourceStarted));
			}, this.executor));
		}
		long deadlineNanos = started + this.deadline.toNanos();
		List<List<BibRecord>> results = new ArrayList<>();
		List<SourceStatus> statuses = new ArrayList<>();
		for (Map.Entry<SourceConnector, CompletableFuture<Timed>> entry : pending.entrySet()) {
			SourceConnector connector = entry.getKey();
			CompletableFuture<Timed> future = entry.getValue();
			try {
				Timed timed = future.get(Math.max(0, deadlineNanos - System.nanoTime()), TimeUnit.NANOSECONDS);
				SourcePage sourcePage = timed.page();
				results.add(sourcePage.records());
				statuses.add(new SourceStatus(connector.id(), connector.label(), State.OK, sourcePage.records().size(),
						sourcePage.total(), timed.elapsedMillis(), sourcePage.note()));
			}
			catch (TimeoutException ex) {
				future.cancel(true);
				statuses.add(failed(connector, State.TIMEOUT, connector.label() + " did not respond in time", started));
			}
			catch (ExecutionException ex) {
				statuses.add(describeFailure(connector, ex.getCause(), started));
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				statuses.add(failed(connector, State.ERROR, "Search was interrupted", started));
			}
		}
		return new SearchResult(query, page, this.pageSize, this.merger.merge(results), statuses);
	}

	public SourceRegistry registry() {
		return this.registry;
	}

	private SourceStatus describeFailure(SourceConnector connector, Throwable cause, long started) {
		if (cause instanceof SourceUnavailableException unavailable) {
			log.warn("{} search failed: {}", connector.id().key(), unavailable.getMessage());
			return failed(connector, unavailable.isTimeout() ? State.TIMEOUT : State.ERROR, unavailable.getMessage(),
					started);
		}
		log.error("{} search failed unexpectedly", connector.id().key(), cause);
		return failed(connector, State.ERROR, connector.label() + " could not be searched", started);
	}

	private static SourceStatus failed(SourceConnector connector, State state, String message, long started) {
		return new SourceStatus(connector.id(), connector.label(), state, 0, -1, elapsedMillis(started), message);
	}

	private static long elapsedMillis(long startedNanos) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
	}

	private record Timed(SourcePage page, long elapsedMillis) {
	}

	@Override
	public void destroy() {
		this.executor.shutdownNow();
	}

}
