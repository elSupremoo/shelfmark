package dev.supreme.shelfmark.config;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

class OutboundHostPolicyTest {

	@RegisterExtension
	static WireMockExtension server = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

	@Test
	void baseUrlsOutsideTheAllowlistAreRejectedAtStartup() {
		HttpClientFactory factory = new HttpClientFactory(RestClient.builder(),
				new OutboundHostPolicy(List.of("openlibrary.org")), "test");

		assertThatThrownBy(() -> factory.create("Example", URI.create("https://example.com"), Duration.ofSeconds(1)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("not in shelfmark.http.allowed-hosts");
	}

	@Test
	void requestsToOtherHostsAreBlockedEvenWithAnAbsoluteUri() {
		server.stubFor(get(urlPathEqualTo("/ok")).willReturn(aResponse().withBody("fine")));
		RestClient client = new HttpClientFactory(RestClient.builder(), new OutboundHostPolicy(List.of("localhost")), "test")
			.create("Local", URI.create(server.baseUrl()), Duration.ofSeconds(1));

		assertThat(client.get().uri("/ok").retrieve().body(String.class)).isEqualTo("fine");
		// 127.0.0.1 is the same machine but not the same host name, so the allowlist refuses it.
		assertThatThrownBy(() -> client.get()
			.uri("http://127.0.0.1:" + server.getPort() + "/ok")
			.retrieve()
			.body(String.class)).isInstanceOf(ResourceAccessException.class)
			.hasRootCauseInstanceOf(OutboundHostPolicy.HostNotAllowedException.class);
	}

	@Test
	void redirectsAreNotFollowed() {
		server.stubFor(get(urlPathEqualTo("/moved")).willReturn(aResponse().withStatus(302)
			.withHeader("Location", "http://127.0.0.1:" + server.getPort() + "/elsewhere")));
		RestClient client = new HttpClientFactory(RestClient.builder(), new OutboundHostPolicy(List.of("localhost")), "test")
			.create("Local", URI.create(server.baseUrl()), Duration.ofSeconds(1));

		assertThat(client.get().uri("/moved").retrieve().toBodilessEntity().getStatusCode().value()).isEqualTo(302);
		assertThat(server.getAllServeEvents()).hasSize(1);
	}

	@Test
	void hostComparisonIgnoresCase() {
		OutboundHostPolicy policy = new OutboundHostPolicy(List.of("OpenLibrary.org"));
		assertThat(policy.allows(URI.create("https://openlibrary.org/search.json"))).isTrue();
		assertThat(policy.allows(URI.create("https://openlibrary.org.evil.test/"))).isFalse();
	}

}
