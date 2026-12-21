package dev.supreme.shelfmark;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import org.springframework.web.client.RestClient;

import dev.supreme.shelfmark.config.HttpClientFactory;
import dev.supreme.shelfmark.config.OutboundHostPolicy;

/** Test fixtures: small, trimmed copies of real responses from each upstream service. */
public final class Fixtures {

	private Fixtures() {
	}

	public static String read(String path) {
		return new String(bytes(path), StandardCharsets.UTF_8);
	}

	public static byte[] bytes(String path) {
		try (InputStream in = Fixtures.class.getResourceAsStream("/fixtures/" + path)) {
			if (in == null) {
				throw new IllegalArgumentException("No fixture at " + path);
			}
			return in.readAllBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	/** A RestClient wired the same way as in the application, allowed to reach localhost only. */
	public static RestClient localClient(String baseUrl, Duration timeout) {
		HttpClientFactory factory = new HttpClientFactory(RestClient.builder(), new OutboundHostPolicy(List.of("localhost")),
				"shelfmark-test");
		return factory.create("test", URI.create(baseUrl), timeout);
	}

}
