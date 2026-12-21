package dev.supreme.shelfmark.source;

/**
 * The upstream service could not answer: it timed out, returned an error status or sent a
 * body that could not be parsed.
 */
public class SourceUnavailableException extends RuntimeException {

	private final boolean timeout;

	public SourceUnavailableException(String message, boolean timeout, Throwable cause) {
		super(message, cause);
		this.timeout = timeout;
	}

	public boolean isTimeout() {
		return this.timeout;
	}

}
