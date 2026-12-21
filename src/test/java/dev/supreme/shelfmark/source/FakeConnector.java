package dev.supreme.shelfmark.source;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** A scripted connector for tests that do not need HTTP. */
public final class FakeConnector implements SourceConnector {

	private final SourceId id;

	private final Supplier<SourcePage> answer;

	private final Duration delay;

	private final AtomicInteger searches = new AtomicInteger();

	public FakeConnector(SourceId id, Supplier<SourcePage> answer, Duration delay) {
		this.id = id;
		this.answer = answer;
		this.delay = delay;
	}

	public static FakeConnector returning(SourceId id, BibRecord... records) {
		return new FakeConnector(id, () -> new SourcePage(List.of(records), records.length), Duration.ZERO);
	}

	public static FakeConnector failing(SourceId id, RuntimeException failure) {
		return new FakeConnector(id, () -> {
			throw failure;
		}, Duration.ZERO);
	}

	public static FakeConnector slow(SourceId id, Duration delay) {
		return new FakeConnector(id, () -> new SourcePage(List.of(), 0), delay);
	}

	public int searches() {
		return this.searches.get();
	}

	@Override
	public SourceId id() {
		return this.id;
	}

	@Override
	public String label() {
		return switch (this.id) {
			case LOC -> "Library of Congress";
			case OPEN_LIBRARY -> "Open Library";
			case LOCAL -> "Local index";
		};
	}

	@Override
	public SourcePage search(String query, int page, int pageSize) {
		this.searches.incrementAndGet();
		if (!this.delay.isZero()) {
			try {
				Thread.sleep(this.delay);
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException("interrupted", ex);
			}
		}
		return this.answer.get();
	}

	@Override
	public Optional<BibRecord> fetch(String recordId) {
		return Optional.empty();
	}

	@Override
	public boolean isValidId(String recordId) {
		return true;
	}

	public static BibRecord record(SourceId source, String id, String title, List<String> authors, List<String> isbns) {
		return new BibRecord(source, id, title, authors, null, null, isbns, List.of(), null, null, null, null);
	}

}
