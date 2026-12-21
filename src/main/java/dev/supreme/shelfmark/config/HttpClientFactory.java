package dev.supreme.shelfmark.config;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Builds one {@link RestClient} per upstream service, each with its own timeouts and all of
 * them behind the same host allowlist.
 */
public class HttpClientFactory {

	private final RestClient.Builder template;

	private final OutboundHostPolicy hostPolicy;

	private final String userAgent;

	public HttpClientFactory(RestClient.Builder template, OutboundHostPolicy hostPolicy, String userAgent) {
		this.template = template;
		this.hostPolicy = hostPolicy;
		this.userAgent = userAgent;
	}

	public RestClient create(String name, URI baseUrl, Duration timeout) {
		this.hostPolicy.requireAllowed(baseUrl, name + " base URL");
		HttpClient httpClient = HttpClient.newBuilder()
			.connectTimeout(timeout)
			// Redirects are not followed: a redirect to another host would bypass the allowlist.
			.followRedirects(HttpClient.Redirect.NEVER)
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(timeout);
		return this.template.clone()
			.baseUrl(baseUrl.toString())
			.requestFactory(requestFactory)
			.requestInterceptor(this.hostPolicy)
			.defaultHeader(HttpHeaders.USER_AGENT, this.userAgent)
			.build();
	}

	public OutboundHostPolicy hostPolicy() {
		return this.hostPolicy;
	}

}
