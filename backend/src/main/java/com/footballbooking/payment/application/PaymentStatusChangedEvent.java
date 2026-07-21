package com.footballbooking.payment.application;

import com.footballbooking.payment.domain.PaymentStatus;

public record PaymentStatusChangedEvent(
		Long paymentId,
		Long bookingId,
		Long customerId,
		Long ownerId,
		PaymentStatus oldStatus,
		PaymentStatus newStatus) {
}
