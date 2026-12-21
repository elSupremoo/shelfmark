package dev.supreme.shelfmark.source;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;

import org.springframework.web.client.RestClientResponseException;

/** Turns the exceptions an HTTP call can raise into a {@link SourceUnavailableException}. */
public final class RemoteFailures {

	private RemoteFailures() {
	}

	public static SourceUnavailableException describe(String label, Exception ex) {
		if (isTimeout(ex)) {
			return new SourceUnavailableException(label + " did not respond in time", true, ex);
		}
		if (ex instanceof RestClientResponseException response) {
			return new SourceUnavailableException(
					label + " returned HTTP " + response.getStatusCode().value(), false, ex);
		}
		return new SourceUnavailableException(label + " could not be reached", false, ex);
	}

	static boolean isTimeout(Throwable ex) {
		for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof HttpTimeoutException || cause instanceof SocketTimeoutException) {
				return true;
			}
		}
		return false;
	}

}
