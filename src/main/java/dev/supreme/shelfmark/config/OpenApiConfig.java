package dev.supreme.shelfmark.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

	public static final String API_KEY_SCHEME = "adminApiKey";

	@Bean
	OpenAPI shelfmarkOpenApi() {
		return new OpenAPI()
			.info(new Info().title("shelfmark API")
				.version("0.1.0")
				.description("Federated search over the Library of Congress catalog, Open Library and a local "
						+ "index of records harvested over OAI-PMH.")
				.license(new License().name("MIT").url("https://opensource.org/licenses/MIT")))
			.components(new Components().addSecuritySchemes(API_KEY_SCHEME,
					new SecurityScheme().type(SecurityScheme.Type.APIKEY)
						.in(SecurityScheme.In.HEADER)
						.name(ApiKeyFilter.HEADER)));
	}

}
