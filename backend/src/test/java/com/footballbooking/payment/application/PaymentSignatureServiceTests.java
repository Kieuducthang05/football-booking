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

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.ValueSource(strings = {"reference", "transaction", "amount", "status", "reason"})
	void changingBusinessFieldsInvalidatesSignature(String field) {
		var original = callback(Instant.parse("2026-10-10T00:00:00Z"));
		String signature = signatureService.sign(PaymentProvider.VNPAY, original);
		var modified = new PaymentCallbackRequest(
				field.equals("reference") ? "PAY-other" : original.paymentReference(),
				field.equals("transaction") ? "transaction-other" : original.providerTransactionId(),
				field.equals("amount") ? new BigDecimal("1.00") : original.amount(),
				field.equals("status") ? PaymentCallbackStatus.FAILED : original.status(),
				original.timestamp(), field.equals("reason") ? "altered reason" : original.failureReason());
		assertThat(signatureService.verify(PaymentProvider.VNPAY, modified, signature)).isFalse();
	}

	@Test
	void signatureCannotBeReusedForAnotherProvider() {
		var request = callback(Instant.parse("2026-10-10T00:00:00Z"));
		String signature = signatureService.sign(PaymentProvider.VNPAY, request);
		for (var provider : PaymentProvider.values()) {
			if (provider != PaymentProvider.VNPAY) {
				assertThat(signatureService.verify(provider, request, signature)).isFalse();
			}
		}
	}

	@Test
	void malformedOrWrongSignaturesAreRejected() {
		var request = callback(Instant.parse("2026-10-10T00:00:00Z"));
		for (String signature : new String[] {null, "", " ", "not-hex", "a".repeat(63), "a".repeat(66), "0".repeat(64)}) {
			assertThat(signatureService.verify(PaymentProvider.VNPAY, request, signature)).isFalse();
		}
	}

	@Test
	void equivalentAmountsAndSupportedSignatureFormattingRemainValid() {
		var request = callback(Instant.parse("2026-10-10T00:00:00Z"));
		String signature = signatureService.sign(PaymentProvider.VNPAY, request);
		var equivalent = new PaymentCallbackRequest(request.paymentReference(), request.providerTransactionId(),
				new BigDecimal("100000"), request.status(), request.timestamp(), null);
		assertThat(signatureService.verify(PaymentProvider.VNPAY, equivalent,
				" SHA256=" + signature.toUpperCase(java.util.Locale.ROOT) + " ")).isTrue();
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
