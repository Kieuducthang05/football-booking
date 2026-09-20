package com.footballbooking.payment.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.domain.Refund;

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
		Instant updatedAt,
		long version,
		List<RefundResponse> refunds) {

	public static PaymentResponse from(
			Payment payment,
			String paymentUrl,
			List<Refund> refunds) {
		Refund latestRefund = refunds.isEmpty() ? null : refunds.getFirst();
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
				latestRefund == null ? payment.getRefundReference() : latestRefund.getAttemptReference(),
				payment.getPaidAt(),
				latestRefund == null ? payment.getRefundedAt() : latestRefund.getAcknowledgedAt(),
				payment.getFailedReason(),
				latestRefund == null ? payment.getRefundReason() : latestRefund.getReason(),
				payment.getCreatedAt(),
				payment.getUpdatedAt(),
				payment.getVersion(),
				refunds.stream().map(RefundResponse::from).toList());
	}
}
