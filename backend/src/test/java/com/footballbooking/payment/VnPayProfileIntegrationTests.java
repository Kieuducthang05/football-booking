package com.footballbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.payment.application.PaymentGateway;
import com.footballbooking.payment.domain.PaymentProvider;

// Resolve the same Spring profile as compose.prod, with the inherited Testcontainers
// datasource and synthetic merchant fixture. No external listener or provider calls.
@SpringBootTest(properties = {
		"ADMIN_EMAIL=admin@fixture.test", "ADMIN_PASSWORD=test-only-admin-password",
		"MAIL_HOST=localhost", "MAIL_PORT=1", "CORS_ALLOWED_ORIGINS=https://merchant.test"
})
@AutoConfigureMockMvc
@ActiveProfiles(value = "prod", inheritProfiles = false)
class VnPayProfileIntegrationTests extends PostgresIntegrationTest {

	@Test
	void sandboxUsesVnPayRoutesWithoutDemoOrLegacyCallbacks(
			@Autowired PaymentGateway gateway, @Autowired MockMvc mvc,
			@Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings)
			throws Exception {
		assertThat(gateway.provider()).isEqualTo(PaymentProvider.VNPAY);
		Set<String> routes = mappings.getHandlerMethods().keySet().stream()
				.flatMap(mapping -> mapping.getPatternValues().stream()).collect(Collectors.toSet());
		assertThat(routes).contains("/api/payments/vnpay/return", "/api/payments/vnpay/ipn")
				.noneMatch(path -> path.startsWith("/api/demo/") || path.contains("/mock")
						|| path.startsWith("/api/payments/callbacks/"));
		mvc.perform(get("/api/capabilities")).andExpect(status().isOk())
				.andExpect(jsonPath("$.paymentMode").value("VNPAY"))
				.andExpect(jsonPath("$.mockCheckout").value(false))
				.andExpect(jsonPath("$.mockObservations").value(false))
				.andExpect(jsonPath("$.mockRefunds").value(false));
	}
}
