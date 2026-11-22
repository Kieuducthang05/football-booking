package com.footballbooking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@AutoConfigureMockMvc
class OpenApiContractIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void fixedSlotEndpointsAndBookingContractArePublished() throws Exception {
		String openApi = mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		JsonNode root = objectMapper.readTree(openApi);

		assertThat(root.path("paths").has("/api/owner/fields/{fieldId}/slot-plans"))
				.isTrue();
		assertThat(root.path("paths").has("/api/owner/fields/{fieldId}/slot-plans/preview"))
				.isTrue();
		assertThat(root.path("paths").has("/api/owner/fields/{fieldId}/slot-overrides"))
				.isTrue();
		assertThat(root.path("paths").has("/api/owner/fields/{id}/prices"))
				.isFalse();
		assertThat(root.path("paths").has("/api/owner/field-prices/{priceId}"))
				.isFalse();
		assertThat(root.path("paths").has("/api/stadium-applications")).isTrue();
		assertThat(root.path("paths").has("/api/stadium-applications/me")).isTrue();
		assertThat(root.path("paths").has("/api/admin/stadium-applications/{id}/approve")).isTrue();
		assertThat(root.path("paths").has("/api/admin/stadium-applications/{id}/reject")).isTrue();
		assertThat(root.path("paths").has("/api/owner-requests")).isFalse();
		assertThat(root.path("paths").path("/api/owner/stadiums").has("post")).isFalse();
		assertThat(root.path("paths").has("/api/admin/stadiums/{id}/approve")).isFalse();
		assertThat(root.path("paths").has("/api/admin/stadiums/{id}/reject")).isFalse();
		assertThat(root.path("components").path("schemas").has("StadiumApplicationResponse")).isTrue();
		assertThat(root.path("components").path("schemas").has("OwnerRequestResponse")).isFalse();

		JsonNode createBooking = root.path("components").path("schemas")
				.path("CreateBookingRequest");
		assertThat(createBooking.path("properties").has("slotTemplateId")).isTrue();
		assertThat(createBooking.path("properties").has("startTime")).isFalse();
		assertThat(createBooking.path("properties").has("endTime")).isFalse();
		assertThat(createBooking.path("required").toString()).contains("slotTemplateId");
		JsonNode createBookingOperation = root.path("paths").path("/api/bookings").path("post");
		assertThat(createBookingOperation.path("parameters").toString())
				.contains("Idempotency-Key")
				.contains("\"required\":true");
		assertThat(createBookingOperation.path("responses").has("200")).isTrue();
		assertThat(createBookingOperation.path("responses").has("201")).isTrue();
		JsonNode createOfflineBooking = root.path("components").path("schemas")
				.path("CreateOwnerOfflineBookingRequest");
		assertThat(root.path("paths").path("/api/owner/bookings").has("post")).isTrue();
		assertThat(createOfflineBooking.path("properties").has("customerId")).isTrue();
		assertThat(createOfflineBooking.path("properties").has("fieldId")).isTrue();
		assertThat(createOfflineBooking.path("properties").has("bookingDate")).isTrue();
		assertThat(createOfflineBooking.path("properties").has("slotTemplateId")).isTrue();
		assertThat(createOfflineBooking.path("properties").has("totalPrice")).isFalse();
		assertThat(createOfflineBooking.path("properties").has("status")).isFalse();
		assertThat(createOfflineBooking.path("properties").has("source")).isFalse();
		JsonNode createPaymentRequest = root.path("components").path("schemas")
				.path("CreatePaymentRequest");
		assertThat(createPaymentRequest.path("properties").path("method").path("enum").toString())
				.isEqualTo("[\"VNPAY\"]");
		assertThat(root.path("paths").has("/api/payments/vnpay/ipn")).isTrue();
		assertThat(root.path("paths").has("/api/payments/vnpay/return")).isTrue();
		assertThat(root.path("paths").has("/api/payments/callbacks/{provider}")).isFalse();

		JsonNode availability = root.path("components").path("schemas")
				.path("AvailabilitySlotResponse");
		assertThat(availability.path("properties").has("status")).isTrue();
		assertThat(availability.path("properties").has("pricingMode")).isFalse();
		assertThat(availability.path("properties").has("unitPrice")).isFalse();
		assertThat(availability.path("properties").has("totalPrice")).isFalse();
		assertThat(root.path("components").path("schemas")
				.path("BookingResponse").path("properties").has("pricingMode"))
				.isTrue();
		JsonNode booking = root.path("components").path("schemas").path("BookingResponse");
		assertThat(booking.path("properties").has("bookingPrice")).isTrue();
		assertThat(booking.path("properties").has("grossAmount")).isTrue();
		assertThat(booking.path("properties").has("currency")).isTrue();
		assertThat(booking.path("properties").has("financialSnapshotProvenance")).isTrue();
		assertThat(booking.path("properties").has("startAt")).isTrue();
		assertThat(booking.path("properties").path("startAt").path("format").asText())
				.isEqualTo("date-time");
		assertThat(booking.path("properties").has("endAt")).isTrue();
		assertThat(booking.path("properties").has("expiresAt")).isTrue();
		assertThat(booking.path("properties").has("completedAt")).isTrue();
		assertThat(booking.path("properties").has("cancelledAt")).isTrue();
		assertThat(booking.path("properties").has("temporalSnapshotProvenance")).isTrue();
		assertThat(booking.path("properties").has("cancellationPolicySnapshotProvenance"))
				.isTrue();
		assertThat(booking.path("properties").has("cancellationPolicySnapshot")).isTrue();
		assertThat(booking.path("properties").has("customerId")).isTrue();
		assertThat(booking.path("properties").path("source").path("enum").toString())
				.contains("OFFLINE_BOOKING");

		JsonNode payment = root.path("components").path("schemas").path("PaymentResponse");
		assertThat(payment.path("properties").path("status").path("enum").toString())
				.isEqualTo("[\"UNPAID\",\"PENDING\",\"PAID\",\"FAILED\",\"NEEDS_REVIEW\"]");
		assertThat(payment.path("properties").has("refunds")).isTrue();
		assertThat(payment.path("properties").has("version")).isTrue();
		assertThat(payment.path("properties").has("paymentAttemptId")).isTrue();
		assertThat(payment.path("properties").has("providerTransactionReference")).isTrue();
		JsonNode refund = root.path("components").path("schemas").path("RefundResponse");
		assertThat(refund.path("properties").path("status").path("enum").toString())
				.isEqualTo(
						"[\"REFUND_PENDING\",\"REFUNDED\",\"REFUND_FAILED\",\"NEEDS_REVIEW\"]");
		assertThat(refund.path("properties").has("attemptReference")).isTrue();
		assertThat(refund.path("properties").has("amount")).isTrue();
		assertThat(refund.path("properties").has("version")).isTrue();

		String output = System.getProperty("openapi.output");
		if (output != null && !output.isBlank()) {
			Path outputPath = Path.of(output).toAbsolutePath().normalize();
			Files.createDirectories(outputPath.getParent());
			Files.writeString(outputPath, openApi);
		}
	}
}
