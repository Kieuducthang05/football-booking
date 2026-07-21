package com.footballbooking.payment.api;

import java.math.BigDecimal;
import java.time.Instant;

import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.PaymentStatus;

public record PaymentResponse(
		Long id,
		Long bookingId,
		BigDecimal amount,
		PaymentMethod method,
		PaymentStatus status,
		PaymentProvider provider,
		String paymentReference,
		String paymentUrl,
		String providerTransactionId,
		String refundReference,
		Instant paidAt,
		Instant refundedAt,
		String failedReason,
		String refundReason,
		Instant createdAt,
		Instant updatedAt) {

	public static PaymentResponse from(Payment payment, String paymentUrl) {
		return new PaymentResponse(
				payment.getId(),
				payment.getBooking().getId(),
				payment.getAmount(),
				payment.getMethod(),
				payment.getStatus(),
				payment.getProvider(),
				payment.getPaymentReference(),
				paymentUrl,
				payment.getProviderTransactionId(),
				payment.getRefundReference(),
				payment.getPaidAt(),
				payment.getRefundedAt(),
				payment.getFailedReason(),
				payment.getRefundReason(),
				payment.getCreatedAt(),
				payment.getUpdatedAt());
	}
}
