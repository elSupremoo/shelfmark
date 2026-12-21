package dev.supreme.shelfmark.config;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Refuses any outbound request whose host is not on the configured allowlist. Base URLs are
 * checked once at startup, and every request is checked again here in case a redirect or a
 * future code path builds a URI from data it should not trust.
 */
public final class OutboundHostPolicy implements ClientHttpRequestInterceptor {

	private final Set<String> allowedHosts;

	public OutboundHostPolicy(Iterable<String> allowedHosts) {
		Set<String> hosts = new java.util.LinkedHashSet<>();
		for (String host : allowedHosts) {
			if (host != null && !host.isBlank()) {
				hosts.add(host.trim().toLowerCase(Locale.ROOT));
			}
		}
		this.allowedHosts = Set.copyOf(hosts);
	}

	public boolean allows(URI uri) {
		return uri != null && uri.getHost() != null
				&& this.allowedHosts.contains(uri.getHost().toLowerCase(Locale.ROOT));
	}

	public void requireAllowed(URI uri, String purpose) {
		if (!allows(uri)) {
			throw new IllegalStateException("%s points at %s, which is not in shelfmark.http.allowed-hosts %s"
				.formatted(purpose, uri, this.allowedHosts.stream().sorted().collect(Collectors.joining(", ", "[", "]"))));
		}
	}

	@Override
	public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
			throws IOException {
		if (!allows(request.getURI())) {
			throw new HostNotAllowedException(request.getURI().getHost());
		}
		return execution.execute(request, body);
	}

	public static final class HostNotAllowedException extends IOException {

		public HostNotAllowedException(String host) {
			super("Outbound requests to host '" + host + "' are not allowed");
		}

	}

}
