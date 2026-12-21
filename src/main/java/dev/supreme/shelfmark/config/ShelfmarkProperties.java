package dev.supreme.shelfmark.config;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("shelfmark")
public record ShelfmarkProperties(
		@DefaultValue Admin admin,
		@DefaultValue Http http,
		@DefaultValue Sources sources,
		@DefaultValue Cache cache,
		@DefaultValue Search search,
		@DefaultValue Harvest harvest) {

	/**
	 * @param apiKey value expected in the {@code X-API-Key} header; when blank the admin
	 *     endpoints refuse every request
	 */
	public record Admin(@DefaultValue("") String apiKey) {
	}

	/**
	 * @param allowedHosts the only hosts outbound HTTP requests may reach
	 */
	public record Http(
			@DefaultValue("lx2.loc.gov,openlibrary.org,oaktrust.library.tamu.edu") List<String> allowedHosts,
			@DefaultValue("shelfmark/0.1") String userAgent) {
	}

	public record Sources(
			@DefaultValue Remote loc,
			@DefaultValue Remote openlibrary,
			@DefaultValue Local local) {
	}

	public record Remote(
			@DefaultValue("true") boolean enabled,
			URI baseUrl,
			@DefaultValue("5s") Duration timeout) {
	}

	public record Local(@DefaultValue("true") boolean enabled, @DefaultValue("Local repository index") String label) {
	}

	public record Cache(@DefaultValue("10m") Duration ttl, @DefaultValue("500") int maxEntries) {
	}

	/**
	 * @param pageSize records requested from each source per page
	 * @param deadline how long a search waits for any one source before reporting it as timed out
	 */
	public record Search(@DefaultValue("10") int pageSize, @DefaultValue("6s") Duration deadline) {
	}

	/**
	 * @param baseUrl OAI-PMH base URL of the repository to harvest
	 * @param set default setSpec, blank for the whole repository
	 * @param delay pause between consecutive requests to the repository
	 * @param maxRecords default cap on records read per run
	 * @param maxRecordsLimit the largest cap a caller may ask for
	 */
	public record Harvest(
			URI baseUrl,
			@DefaultValue("OAKTrust") String repositoryName,
			@DefaultValue("oai_dc") String metadataPrefix,
			@DefaultValue("") String set,
			@DefaultValue("2s") Duration delay,
			@DefaultValue("60s") Duration timeout,
			@DefaultValue("200") int maxRecords,
			@DefaultValue("5000") int maxRecordsLimit,
			@DefaultValue("50") int chunkSize) {
	}

}
