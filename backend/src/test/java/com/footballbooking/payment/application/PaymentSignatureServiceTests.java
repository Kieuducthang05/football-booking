package com.footballbooking.payment.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.footballbooking.payment.api.PaymentCallbackRequest;
import com.footballbooking.payment.api.PaymentCallbackStatus;
import com.footballbooking.payment.domain.PaymentProvider;

class PaymentSignatureServiceTests {

	private final PaymentSignatureService signatureService = new PaymentSignatureService(
			new PaymentProperties(
					"test-only-payment-callback-secret-at-least-32-bytes",
					"https://example.test/checkout"));

	@Test
	void timestampIsAuthenticatedByTheCallbackSignature() {
		PaymentCallbackRequest original = callback(Instant.parse("2026-09-30T12:00:00Z"));
		String signature = signatureService.sign(PaymentProvider.VNPAY, original);
		PaymentCallbackRequest replayWithChangedTimestamp = callback(
				Instant.parse("2026-09-30T12:01:00Z"));

		assertThat(signatureService.verify(PaymentProvider.VNPAY, original, signature)).isTrue();
		assertThat(signatureService.verify(
				PaymentProvider.VNPAY,
				replayWithChangedTimestamp,
				signature)).isFalse();
	}

	private PaymentCallbackRequest callback(Instant timestamp) {
		return new PaymentCallbackRequest(
				"PAY-reference",
				"transaction-1",
				new BigDecimal("100000.00"),
				PaymentCallbackStatus.PAID,
				timestamp,
				null);
	}
}
