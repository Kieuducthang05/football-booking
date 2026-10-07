package com.footballbooking.payment.application;

import java.math.BigDecimal;

import com.footballbooking.payment.domain.ProviderEventResult;

public record GatewayObservation(
		boolean structurallyValid,
		boolean signatureVerified,
		boolean merchantMatches,
		String merchantAccountFingerprint,
		String merchantTransactionReference,
		String providerTransactionId,
		String providerPayDate,
		BigDecimal amount,
		String currency,
		String responseCode,
		String transactionStatus,
		ProviderEventResult result,
		String canonicalPayload,
		String canonicalPayloadHash,
		String parseFailureReason) {
}
