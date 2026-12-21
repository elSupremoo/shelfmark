package dev.supreme.shelfmark.config;

import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.jdbc.support.MetaDataAccessException;
import org.springframework.web.client.RestClient;

import dev.supreme.shelfmark.search.RecordMerger;
import dev.supreme.shelfmark.search.SearchService;
import dev.supreme.shelfmark.source.CachingSourceConnector;
import dev.supreme.shelfmark.source.SourceConnector;
import dev.supreme.shelfmark.source.SourceRegistry;
import dev.supreme.shelfmark.source.loc.LocSruConnector;
import dev.supreme.shelfmark.source.local.LocalIndexConnector;
import dev.supreme.shelfmark.source.local.LocalIndexSearch;
import dev.supreme.shelfmark.source.local.LocalRecordRepository;
import dev.supreme.shelfmark.source.local.PortableLikeSearch;
import dev.supreme.shelfmark.source.local.PostgresFullTextSearch;
import dev.supreme.shelfmark.source.openlibrary.OpenLibraryConnector;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ShelfmarkProperties.class)
public class SourcesConfig {

	private static final Logger log = LoggerFactory.getLogger(SourcesConfig.class);

	@Bean
	HttpClientFactory httpClientFactory(ShelfmarkProperties properties) {
		return new HttpClientFactory(RestClient.builder(), new OutboundHostPolicy(properties.http().allowedHosts()),
				properties.http().userAgent());
	}

	@Bean
	LocalIndexSearch localIndexSearch(DataSource dataSource) throws MetaDataAccessException {
		String product = JdbcUtils.extractDatabaseMetaData(dataSource, metaData -> metaData.getDatabaseProductName());
		NamedParameterJdbcTemplate jdbc = new NamedParameterJdbcTemplate(dataSource);
		LocalIndexSearch search = "PostgreSQL".equalsIgnoreCase(product) ? new PostgresFullTextSearch(jdbc)
				: new PortableLikeSearch(jdbc);
		log.info("Local index search on {} uses {}", product, search.name());
		return search;
	}

	@Bean
	SourceRegistry sourceRegistry(ShelfmarkProperties properties, HttpClientFactory clients,
			LocalRecordRepository localRecords, LocalIndexSearch localIndexSearch) {
		ShelfmarkProperties.Sources sources = properties.sources();
		List<SourceConnector> connectors = new ArrayList<>();
		if (sources.loc().enabled()) {
			connectors.add(new LocSruConnector(
					clients.create("Library of Congress SRU", sources.loc().baseUrl(), sources.loc().timeout())));
		}
		if (sources.openlibrary().enabled()) {
			connectors.add(new OpenLibraryConnector(clients.create("Open Library", sources.openlibrary().baseUrl(),
					sources.openlibrary().timeout())));
		}
		if (sources.local().enabled()) {
			connectors.add(new LocalIndexConnector(localRecords, localIndexSearch, sources.local().label()));
		}
		ShelfmarkProperties.Cache cache = properties.cache();
		return new SourceRegistry(connectors.stream()
			.map(c -> c.cacheable() ? new CachingSourceConnector(c, cache.ttl(), cache.maxEntries()) : c)
			.toList());
	}

	@Bean
	SearchService searchService(SourceRegistry registry, ShelfmarkProperties properties) {
		return new SearchService(registry, new RecordMerger(), properties.search().pageSize(),
				properties.search().deadline());
	}

}
