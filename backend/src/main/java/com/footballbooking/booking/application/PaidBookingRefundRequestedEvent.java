package com.footballbooking.booking.application;

/**
 * Tells the payment workflow to refund any paid payment attached to a rejected
 * booking. If the booking has no paid payment, the payment workflow treats the
 * event as a no-op.
 */
public record PaidBookingRefundRequestedEvent(
		Long bookingId,
		Long customerId,
		String reason) {
}

