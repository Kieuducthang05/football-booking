package com.footballbooking.admin.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.SnapshotProvenance;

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
		Instant startAt,
		Instant endAt,
		Instant expiresAt,
		SnapshotProvenance temporalSnapshotProvenance,
		BigDecimal totalPrice,
		BigDecimal bookingPrice,
		BigDecimal grossAmount,
		String currency,
		SnapshotProvenance financialSnapshotProvenance,
		SnapshotProvenance cancellationPolicySnapshotProvenance,
		BookingStatus status,
		Instant completedAt,
		Instant cancelledAt,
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
				booking.getStartAt(),
				booking.getEndAt(),
				booking.getExpiresAt(),
				booking.getTemporalSnapshotProvenance(),
				booking.getTotalPrice(),
				booking.getFinancialSnapshot().getBookingPrice(),
				booking.getFinancialSnapshot().getGrossAmount(),
				booking.getFinancialSnapshot().getCurrency(),
				booking.getFinancialSnapshotProvenance(),
				booking.getCancellationPolicySnapshotProvenance(),
				booking.getStatus(),
				booking.getCompletedAt(),
				booking.getCancelledAt(),
				booking.getCreatedAt(),
				booking.getUpdatedAt());
	}
}
