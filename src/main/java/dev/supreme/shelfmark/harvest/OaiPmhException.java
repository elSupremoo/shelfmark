package dev.supreme.shelfmark.harvest;

/** An OAI-PMH error response, or a response that could not be fetched or parsed. */
public class OaiPmhException extends RuntimeException {

	private final String code;

	public OaiPmhException(String code, String message) {
		super(code == null ? message : code + ": " + message);
		this.code = code;
	}

	public OaiPmhException(String message, Throwable cause) {
		super(message, cause);
		this.code = null;
	}

	/** The protocol error code, such as {@code badResumptionToken}, or null for transport errors. */
	public String getCode() {
		return this.code;
	}

}
