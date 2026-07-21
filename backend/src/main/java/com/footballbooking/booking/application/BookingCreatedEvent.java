package com.footballbooking.booking.application;

public record BookingCreatedEvent(
		Long bookingId,
		String bookingCode,
		Long customerId,
		Long ownerId) {
}
