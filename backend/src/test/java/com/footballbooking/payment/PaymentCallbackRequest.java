package com.footballbooking.payment.api;

import java.math.BigDecimal;

/** Test-compilation shim for the disabled pre-S2-02A callback suite. */
public record PaymentCallbackRequest(
		String paymentReference,
		String providerTransactionId,
		BigDecimal amount,
		PaymentCallbackStatus status,
		String failureReason) {
}
