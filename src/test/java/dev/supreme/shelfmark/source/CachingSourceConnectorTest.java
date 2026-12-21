package dev.supreme.shelfmark.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class CachingSourceConnectorTest {

	@Test
	void repeatedSearchesAreServedFromTheCache() {
		FakeConnector delegate = FakeConnector.returning(SourceId.LOC);
		CachingSourceConnector cached = new CachingSourceConnector(delegate, Duration.ofMinutes(5), 10);

		cached.search("Data  Visualization", 1, 10);
		cached.search("data visualization", 1, 10);
		cached.search("data visualization", 2, 10);

		assertThat(delegate.searches()).isEqualTo(2);
		assertThat(cached.cachedSearches()).isEqualTo(2);
	}

	@Test
	void failuresAreNotCached() {
		AtomicInteger calls = new AtomicInteger();
		FakeConnector flaky = new FakeConnector(SourceId.LOC, () -> {
			if (calls.incrementAndGet() == 1) {
				throw new SourceUnavailableException("down", false, null);
			}
			return new SourcePage(List.of(), 0);
		}, Duration.ZERO);
		CachingSourceConnector cached = new CachingSourceConnector(flaky, Duration.ofMinutes(5), 10);

		assertThatThrownBy(() -> cached.search("maps", 1, 10)).isInstanceOf(SourceUnavailableException.class);
		assertThat(cached.search("maps", 1, 10).records()).isEmpty();
		assertThat(calls.get()).isEqualTo(2);
	}

}
