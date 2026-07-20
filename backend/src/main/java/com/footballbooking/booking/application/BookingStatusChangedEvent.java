package com.footballbooking.booking.application;

import com.footballbooking.booking.domain.BookingStatus;

/**
 * Integration event consumed by notification delivery in the notification workflow.
 */
public record BookingStatusChangedEvent(
		Long bookingId,
		Long customerId,
		Long ownerId,
		BookingStatus oldStatus,
		BookingStatus newStatus,
		Long changedByUserId,
		String reason) {
}

