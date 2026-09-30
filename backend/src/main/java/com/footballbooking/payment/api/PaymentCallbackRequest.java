package com.footballbooking.payment.api;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PaymentCallbackRequest(
		@NotBlank @Size(max = 64) String paymentReference,
		@NotBlank @Size(max = 128) String providerTransactionId,
		@NotNull @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal amount,
		@NotNull PaymentCallbackStatus status,
		@NotNull Instant timestamp,
		@Size(max = 1000) String failureReason) {
}
