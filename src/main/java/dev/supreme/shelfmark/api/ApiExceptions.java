package dev.supreme.shelfmark.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** Errors the API layer raises; each renders as an RFC 9457 problem detail. */
final class ApiExceptions {

	private ApiExceptions() {
	}

	static ErrorResponseException of(HttpStatus status, String title, String detail) {
		ErrorResponseException ex = new ErrorResponseException(status);
		ex.getBody().setTitle(title);
		ex.getBody().setDetail(detail);
		return ex;
	}

}
