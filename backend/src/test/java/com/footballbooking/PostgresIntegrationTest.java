package com.footballbooking;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;

@ActiveProfiles("test")
public abstract class PostgresIntegrationTest {

	private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine")
			.withDatabaseName("football_booking_test")
			.withUsername("test")
			.withPassword("test");

	static {
		POSTGRES.start();
	}

	@DynamicPropertySource
	static void configureIntegrationTest(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		registry.add("spring.datasource.username", POSTGRES::getUsername);
		registry.add("spring.datasource.password", POSTGRES::getPassword);
		registry.add("JWT_SECRET", () -> "test-only-jwt-secret-with-at-least-32-bytes");
		registry.add(
				"PAYMENT_CALLBACK_SECRET",
				() -> "test-only-payment-callback-secret-at-least-32-bytes");
		registry.add("app.auth.jwt-secret", () -> "test-only-jwt-secret-with-at-least-32-bytes");
		registry.add(
				"app.cors.allowed-origins",
				() -> "http://localhost:3000,http://localhost:5173");
		registry.add(
				"app.chat.websocket.allowed-origins",
				() -> "http://localhost:3000,http://localhost:5173");
		registry.add("app.security.activity-rate-limit.enabled", () -> "false");
		registry.add("debug", () -> "false");
		registry.add("logging.level.root", () -> "INFO");
	}
}
