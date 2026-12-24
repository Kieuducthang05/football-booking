package com.footballbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.footballbooking.payment.application.GatewayObservation;
import com.footballbooking.payment.domain.ProviderEventResult;
import com.footballbooking.payment.infrastructure.vnpay.VnPayPaymentGateway;
import com.footballbooking.payment.infrastructure.vnpay.VnPayProperties;

import tools.jackson.databind.ObjectMapper;

class VnPayMalformedEvidenceTests {

	@ParameterizedTest
	@CsvSource({
			"vnp_TxnRef,100", "vnp_TransactionNo,128", "vnp_PayDate,14",
			"vnp_CurrCode,3", "vnp_ResponseCode,20", "vnp_TransactionStatus,20"
	})
	void valuesAtColumnBoundariesArePreservedWithoutTruncation(String field, int limit) {
		Map<String, String> payload = payload();
		String value = "X".repeat(limit);
		payload.put(field, value);

		GatewayObservation observation = gateway().inspectObservation(payload);

		assertThat(observation.structurallyValid()).isTrue();
		assertThat(normalizedValue(observation, field)).isEqualTo(value);
	}

	@ParameterizedTest
	@CsvSource({
			"vnp_TxnRef,100", "vnp_TransactionNo,128", "vnp_PayDate,14",
			"vnp_CurrCode,3", "vnp_ResponseCode,20", "vnp_TransactionStatus,20"
	})
	void oversizedNormalizedFieldsAreNotPassedToBoundedDatabaseColumns(String field, int limit) {
		Map<String, String> payload = payload();
		String invalid = "X".repeat(limit + 1);
		payload.put(field, invalid);
		VnPayPaymentGateway gateway = gateway();

		GatewayObservation observation = gateway.inspectObservation(payload);

		assertThat(observation.structurallyValid()).isFalse();
		assertThat(observation.result()).isEqualTo(ProviderEventResult.UNKNOWN);
		assertThat(normalizedValue(observation, field)).isNull();
		assertThat(gateway.redactRawEvidence(payload)).contains(invalid);
	}

	@ParameterizedTest
	@CsvSource({"vnp_TxnRef", "vnp_TransactionNo", "vnp_PayDate", "vnp_CurrCode",
			"vnp_ResponseCode", "vnp_TransactionStatus"})
	void nulCannotReachPostgresTextColumnsThroughNormalizedFields(String field) {
		Map<String, String> payload = payload();
		payload.put(field, "X\u0000X");

		GatewayObservation observation = gateway().inspectObservation(payload);

		assertThat(observation.structurallyValid()).isFalse();
		assertThat(normalizedValue(observation, field)).isNull();
	}

	@Test
	void rawEvidenceEscapesEveryJsonControlCharacterIncludingNulInKeysAndValues() {
		Map<String, String> payload = payload();
		String controls = "\u0000\b\t\n\f\r\u001f";
		String key = "vnp_note" + controls;
		payload.put(key, "before" + controls + "after");

		String raw = gateway().redactRawEvidence(payload);

		assertThat(raw.chars().anyMatch(character -> character < 0x20)).isFalse();
		assertThat(new ObjectMapper().readTree(raw).get(key).asText())
				.isEqualTo(payload.get(key));
	}

	private String normalizedValue(GatewayObservation value, String field) {
		return switch (field) {
			case "vnp_TxnRef" -> value.merchantTransactionReference();
			case "vnp_TransactionNo" -> value.providerTransactionId();
			case "vnp_PayDate" -> value.providerPayDate();
			case "vnp_CurrCode" -> value.currency();
			case "vnp_ResponseCode" -> value.responseCode();
			case "vnp_TransactionStatus" -> value.transactionStatus();
			default -> throw new IllegalArgumentException(field);
		};
	}

	private Map<String, String> payload() {
		return new LinkedHashMap<>(Map.of(
				"vnp_TxnRef", "FBTEST", "vnp_TransactionNo", "123456",
				"vnp_TmnCode", "TEST0001", "vnp_Amount", "15000000",
				"vnp_ResponseCode", "00", "vnp_TransactionStatus", "00"));
	}

	private VnPayPaymentGateway gateway() {
		return new VnPayPaymentGateway(new VnPayProperties(
				"2.1.0", "TEST0001", "test-only-vnpay-signing-secret-at-least-32-bytes",
				"https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
				"https://merchant.test/api/payments/vnpay/return",
				"https://merchant.test/api/payments/vnpay/ipn", "VND", "00", "00", "other", "vn",
				Duration.ofMinutes(15), Duration.ofDays(180)));
	}
}
