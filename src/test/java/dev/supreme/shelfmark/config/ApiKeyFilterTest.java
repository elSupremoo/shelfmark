package dev.supreme.shelfmark.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

class ApiKeyFilterTest {

	private static ApiKeyFilter filter(String apiKey) {
		MapConfigurationPropertySource source = new MapConfigurationPropertySource();
		source.put("shelfmark.admin.api-key", apiKey);
		ShelfmarkProperties properties = new Binder(source).bindOrCreate("shelfmark",
				Bindable.of(ShelfmarkProperties.class));
		return new ApiKeyFilter(properties, JsonMapper.builder().build());
	}

	private static MockHttpServletResponse run(ApiKeyFilter filter, String path, String key, MockFilterChain chain)
			throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
		if (key != null) {
			request.addHeader(ApiKeyFilter.HEADER, key);
		}
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, chain);
		return response;
	}

	@Test
	void adminEndpointsAreClosedWhenNoKeyIsConfigured() throws Exception {
		MockFilterChain chain = new MockFilterChain();
		MockHttpServletResponse response = run(filter(""), "/api/admin/harvest", "anything", chain);

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentType()).isEqualTo("application/problem+json");
		assertThat(response.getContentAsString()).contains("\"title\":\"Admin endpoints are disabled\"");
		assertThat(chain.getRequest()).isNull();
	}

	@Test
	void wrongKeyIsRejectedAndTheRightKeyPassesThrough() throws Exception {
		ApiKeyFilter filter = filter("s3cret");

		MockFilterChain rejected = new MockFilterChain();
		assertThat(run(filter, "/api/admin/harvest/1", "s3cre", rejected).getStatus()).isEqualTo(401);
		assertThat(rejected.getRequest()).isNull();

		MockFilterChain accepted = new MockFilterChain();
		assertThat(run(filter, "/api/admin/harvest/1", "s3cret", accepted).getStatus()).isEqualTo(200);
		assertThat(accepted.getRequest()).isNotNull();
	}

	@Test
	void otherPathsAreNotGuarded() throws Exception {
		MockFilterChain chain = new MockFilterChain();
		assertThat(run(filter(""), "/api/administrative-notes", null, chain).getStatus()).isEqualTo(200);
		assertThat(chain.getRequest()).isNotNull();
	}

}
