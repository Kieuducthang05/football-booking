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
		registry.add("VNPAY_CONTRACT_VERSION", () -> "2.1.0");
		registry.add("VNPAY_TMN_CODE", () -> "TEST0001");
		registry.add(
				"VNPAY_HASH_SECRET",
				() -> "test-only-vnpay-signing-secret-at-least-32-bytes");
		registry.add(
				"VNPAY_PAYMENT_URL",
				() -> "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html");
		registry.add(
				"VNPAY_RETURN_URL",
				() -> "https://merchant.test/api/payments/vnpay/return");
		registry.add(
				"VNPAY_IPN_URL",
				() -> "https://merchant.test/api/payments/vnpay/ipn");
		registry.add("VNPAY_CURRENCY", () -> "VND");
		registry.add("VNPAY_RESPONSE_SUCCESS_CODE", () -> "00");
		registry.add("VNPAY_TRANSACTION_SUCCESS_CODE", () -> "00");
		registry.add("VNPAY_ORDER_TYPE", () -> "other");
		registry.add("VNPAY_LOCALE", () -> "vn");
		registry.add("VNPAY_CHECKOUT_DURATION", () -> "15m");
		registry.add("app.auth.jwt-secret", () -> "test-only-jwt-secret-with-at-least-32-bytes");
		registry.add(
				"app.cors.allowed-origins",
				() -> "http://localhost:3000,http://localhost:5173");
		registry.add(
				"app.chat.websocket.allowed-origins",
				() -> "http://localhost:3000,http://localhost:5173");
		registry.add("app.security.activity-rate-limit.enabled", () -> "false");
		registry.add("debug", () -> "false");
		// Retry workers are invoked explicitly by tests; do not race test fixture setup/cleanup.
		registry.add("app.payment.online-effect-retry-delay-ms", () -> "3600000");
		registry.add("app.booking.completion.delay-ms", () -> "3600000");
		registry.add("logging.level.root", () -> "INFO");
	}
}
