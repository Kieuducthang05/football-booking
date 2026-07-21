package com.footballbooking.payment.api;

import com.footballbooking.payment.domain.PaymentMethod;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreatePaymentRequest(
		@NotNull @Positive Long bookingId,
		@NotNull PaymentMethod method) {
}
