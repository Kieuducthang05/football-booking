package com.footballbooking.admin.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;

public record AdminBookingResponse(
		Long id,
		String bookingCode,
		Long customerId,
		Long ownerId,
		Long stadiumId,
		Long fieldId,
		LocalDate bookingDate,
		LocalTime startTime,
		LocalTime endTime,
		BigDecimal totalPrice,
		BookingStatus status,
		Instant createdAt,
		Instant updatedAt) {

	public static AdminBookingResponse from(Booking booking) {
		return new AdminBookingResponse(
				booking.getId(),
				booking.getBookingCode(),
				booking.getCustomer().getId(),
				booking.getField().getStadium().getOwner().getId(),
				booking.getField().getStadium().getId(),
				booking.getField().getId(),
				booking.getBookingDate(),
				booking.getStartTime(),
				booking.getEndTime(),
				booking.getTotalPrice(),
				booking.getStatus(),
				booking.getCreatedAt(),
				booking.getUpdatedAt());
	}
}
