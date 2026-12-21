package dev.supreme.shelfmark.config;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import tools.jackson.databind.json.JsonMapper;

/**
 * Guards {@code /api/admin/**} with a shared key in the {@code X-API-Key} header. When no key
 * is configured the admin endpoints are closed rather than open.
 */
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

	public static final String HEADER = "X-API-Key";

	private final byte[] expectedKey;

	private final JsonMapper jsonMapper;

	public ApiKeyFilter(ShelfmarkProperties properties, JsonMapper jsonMapper) {
		String key = properties.admin().apiKey();
		this.expectedKey = key == null || key.isBlank() ? null : key.getBytes(StandardCharsets.UTF_8);
		this.jsonMapper = jsonMapper;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		return !(path.equals("/api/admin") || path.startsWith("/api/admin/"));
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (this.expectedKey == null) {
			reject(request, response, HttpStatus.FORBIDDEN, "Admin endpoints are disabled",
					"No admin API key is configured on this server. Set SHELFMARK_ADMIN_API_KEY to enable them.");
			return;
		}
		String provided = request.getHeader(HEADER);
		// Constant-time comparison so response timing does not leak how much of the key matched.
		if (provided == null || !MessageDigest.isEqual(this.expectedKey, provided.getBytes(StandardCharsets.UTF_8))) {
			reject(request, response, HttpStatus.UNAUTHORIZED, "Missing or invalid API key",
					"Send the admin API key in the " + HEADER + " header.");
			return;
		}
		chain.doFilter(request, response);
	}

	private void reject(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String title,
			String detail) throws IOException {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setTitle(title);
		problem.setInstance(URI.create(request.getRequestURI()));
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		this.jsonMapper.writeValue(response.getOutputStream(), problem);
	}

}
