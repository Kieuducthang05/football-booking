package com.footballbooking.payment.api;

import com.footballbooking.payment.domain.PaymentMethod;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreatePaymentRequest(
		@NotNull @Positive Long bookingId,
		@NotNull
		@Schema(allowableValues = { "BANK_TRANSFER", "VNPAY", "MOMO" })
		PaymentMethod method) {
}
