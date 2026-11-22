package com.footballbooking.payment.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentAttempt;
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
		UUID paymentAttemptId,
		String providerTransactionReference,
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

	@Override
	public String toString() {
		return "PaymentResponse[id=" + id + ", bookingId=" + bookingId
				+ ", status=" + status + ", paymentUrl=[REDACTED]]";
	}

	public static PaymentResponse from(
			Payment payment,
			String paymentUrl,
			PaymentAttempt attempt,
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
				attempt == null ? null : attempt.getAttemptId(),
				attempt == null ? null : attempt.getMerchantTransactionReference(),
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
