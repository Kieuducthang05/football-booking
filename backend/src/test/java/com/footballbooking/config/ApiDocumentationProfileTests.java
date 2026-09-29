package com.footballbooking.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.PropertySource;

class ApiDocumentationProfileTests {

	@ParameterizedTest(name = "{0} exposes API documentation: {1}")
	@CsvSource({
			"application.yaml, false",
			"application-prod.yaml, false",
			"application-local.yaml, true",
			"application-test.yaml, false"
	})
	void configuresApiDocumentationByProfile(String resourceName, boolean expectedEnabled)
			throws IOException {
		PropertySource<?> properties = new YamlPropertySourceLoader()
				.load(resourceName, new ClassPathResource(resourceName))
				.getFirst();

		assertThat(properties.getProperty("springdoc.api-docs.enabled"))
				.isEqualTo(expectedEnabled);
		assertThat(properties.getProperty("springdoc.swagger-ui.enabled"))
				.isEqualTo(expectedEnabled);
	}
}
