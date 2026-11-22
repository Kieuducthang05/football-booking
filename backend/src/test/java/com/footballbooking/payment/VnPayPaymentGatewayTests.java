package com.footballbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.footballbooking.payment.application.GatewayObservation;
import com.footballbooking.payment.api.PaymentResponse;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentAttempt;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.ProviderEventResult;
import com.footballbooking.payment.infrastructure.vnpay.VnPayPaymentGateway;
import com.footballbooking.payment.infrastructure.vnpay.VnPayProperties;

class VnPayPaymentGatewayTests {

	private static final String TEST_SECRET =
			"test-only-vnpay-signing-secret-at-least-32-bytes";
	private static final String OFFICIAL_STYLE_FIXTURE_SIGNATURE =
			"018e8e02d060ef8da30a92beefdb23e43ee6bf3880ab6639d3e107ea30e05374"
					+ "233e28383d59b25f51e18e7fea4a9d7fa1183d0cc886e666f7bc8b467302e182";

	@Test
	void verifiesDeterministicV21HmacSha512Fixture() {
		VnPayPaymentGateway gateway = gateway();
		Map<String, String> fixture = new LinkedHashMap<>();
		fixture.put("vnp_TxnRef", "FBABC");
		fixture.put("vnp_TransactionStatus", "00");
		fixture.put("vnp_TransactionNo", "123456");
		fixture.put("vnp_TmnCode", "TEST0001");
		fixture.put("vnp_ResponseCode", "00");
		fixture.put("vnp_Amount", "15000000");
		fixture.put("vnp_SecureHash", OFFICIAL_STYLE_FIXTURE_SIGNATURE);

		GatewayObservation observation = gateway.inspectObservation(fixture);

		assertThat(observation.structurallyValid()).isTrue();
		assertThat(observation.signatureVerified()).isTrue();
		assertThat(observation.merchantMatches()).isTrue();
		assertThat(observation.amount()).isEqualByComparingTo("150000");
		assertThat(observation.currency()).isEqualTo("VND");
		assertThat(observation.result()).isEqualTo(ProviderEventResult.SUCCESS);
		assertThat(observation.canonicalPayload()).isEqualTo(
				"vnp_Amount=15000000&vnp_ResponseCode=00&vnp_TmnCode=TEST0001"
						+ "&vnp_TransactionNo=123456&vnp_TransactionStatus=00&vnp_TxnRef=FBABC");
	}

	@Test
	void buildsOfficialCheckoutFromPersistedAttemptAndNeverExposesSecret() {
		VnPayPaymentGateway gateway = gateway();
		Payment payment = mock(Payment.class);
		when(payment.getPaymentReference()).thenReturn("PAY-local-reference");
		PaymentAttempt attempt = mock(PaymentAttempt.class);
		when(attempt.getProvider()).thenReturn(PaymentProvider.VNPAY);
		when(attempt.getMerchantAccountFingerprint()).thenReturn(gateway.merchantAccountFingerprint());
		when(attempt.getExpectedAmount()).thenReturn(new BigDecimal("150000.00"));
		when(attempt.getCurrency()).thenReturn("VND");
		when(attempt.getMerchantTransactionReference()).thenReturn("FBABC");
		when(attempt.getPayment()).thenReturn(payment);
		when(attempt.getRequestIpAddress()).thenReturn("127.0.0.1");
		when(attempt.getRequestCreatedAt()).thenReturn(Instant.parse("2026-09-28T03:00:00Z"));
		when(attempt.getRequestExpiresAt()).thenReturn(Instant.parse("2026-09-28T03:15:00Z"));

		String url = gateway.createCheckout(attempt).url();

		assertThat(url)
				.startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?")
				.contains("vnp_Version=2.1.0")
				.contains("vnp_Amount=15000000")
				.contains("vnp_TxnRef=FBABC")
				.contains("vnp_SecureHash=")
				.doesNotContain(TEST_SECRET);
		when(payment.getBooking()).thenReturn(mock(Booking.class));
		assertThat(gateway.createCheckout(attempt).toString())
				.doesNotContain(url, "TEST0001", TEST_SECRET);
		assertThat(PaymentResponse.from(payment, url, attempt, List.of()).toString())
				.doesNotContain(url, "TEST0001", TEST_SECRET);
	}

	@Test
	void tamperingAndWrongMerchantFailClosedAndRawEvidenceIsRedacted() {
		VnPayPaymentGateway gateway = gateway();
		Map<String, String> tampered = new LinkedHashMap<>();
		tampered.put("vnp_TmnCode", "OTHER001");
		tampered.put("vnp_TxnRef", "FBABC");
		tampered.put("vnp_Amount", "1");
		tampered.put("vnp_TransactionNo", "123456");
		tampered.put("vnp_ResponseCode", "00");
		tampered.put("vnp_TransactionStatus", "00");
		tampered.put("vnp_SecureHash", OFFICIAL_STYLE_FIXTURE_SIGNATURE);

		GatewayObservation observation = gateway.inspectObservation(tampered);
		String raw = gateway.redactRawEvidence(tampered);

		assertThat(observation.signatureVerified()).isFalse();
		assertThat(observation.merchantMatches()).isFalse();
		assertThat(raw).contains("[REDACTED]").doesNotContain("OTHER001")
				.doesNotContain(OFFICIAL_STYLE_FIXTURE_SIGNATURE);
	}

	@Test
	void rejectsUnsupportedContractWithoutEchoingSecret() {
		VnPayProperties invalid = properties("2.0.1");

		assertThatThrownBy(() -> new VnPayPaymentGateway(invalid))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("Unsupported VNPay merchant contract version")
				.hasMessageNotContaining(TEST_SECRET);
	}

	@Test
	void configurationStringNeverExposesMerchantCredentials() {
		assertThat(properties("2.1.0").toString())
				.contains("[REDACTED]")
				.doesNotContain(TEST_SECRET, "TEST0001");
	}

	private VnPayPaymentGateway gateway() {
		return new VnPayPaymentGateway(properties("2.1.0"));
	}

	private VnPayProperties properties(String version) {
		return new VnPayProperties(
				version,
				"TEST0001",
				TEST_SECRET,
				"https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
				"https://merchant.test/api/payments/vnpay/return",
				"https://merchant.test/api/payments/vnpay/ipn",
				"VND",
				"00",
				"00",
				"other",
				"vn",
				Duration.ofMinutes(15),
				Duration.ofDays(180));
	}
}
