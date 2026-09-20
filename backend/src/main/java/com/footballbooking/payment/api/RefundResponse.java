package com.footballbooking.payment.api;

import java.math.BigDecimal;
import java.time.Instant;

import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.Refund;
import com.footballbooking.payment.domain.RefundStatus;

public record RefundResponse(
		Long id,
		BigDecimal amount,
		BigDecimal originalPaidAmount,
		PaymentMethod method,
		PaymentProvider provider,
		RefundStatus status,
		String attemptReference,
		String providerReference,
		String providerRefundId,
		String evidenceReference,
		String reason,
		String failureReason,
		String reviewReason,
		Instant acknowledgedAt,
		Instant createdAt,
		Instant updatedAt,
		long version) {

	public static RefundResponse from(Refund refund) {
		return new RefundResponse(
				refund.getId(),
				refund.getAmount(),
				refund.getOriginalPaidAmount(),
				refund.getMethod(),
				refund.getProvider(),
				refund.getStatus(),
				refund.getAttemptReference(),
				refund.getProviderReference(),
				refund.getProviderRefundId(),
				refund.getEvidenceReference(),
				refund.getReason(),
				refund.getFailureReason(),
				refund.getReviewReason(),
				refund.getAcknowledgedAt(),
				refund.getCreatedAt(),
				refund.getUpdatedAt(),
				refund.getVersion());
	}
}
