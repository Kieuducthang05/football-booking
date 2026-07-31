package com.footballbooking.booking.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingPricingMode;
import com.footballbooking.booking.domain.BookingStatus;

public record BookingResponse(
		Long id,
		String bookingCode,
		Long fieldId,
		LocalDate bookingDate,
		LocalTime startTime,
		LocalTime endTime,
		BigDecimal unitPrice,
		BigDecimal totalPrice,
		BookingPricingMode pricingMode,
		Long slotTemplateId,
		Integer durationMinutes,
		BigDecimal fixedSlotPrice,
		BookingStatus status,
		String contactName,
		String contactPhone,
		String notes,
		Instant createdAt,
		Instant updatedAt) {

	public static BookingResponse from(Booking booking) {
		return new BookingResponse(
				booking.getId(),
				booking.getBookingCode(),
				booking.getField().getId(),
				booking.getBookingDate(),
				booking.getStartTime(),
				booking.getEndTime(),
				booking.getUnitPrice(),
				booking.getTotalPrice(),
				booking.getPricingMode(),
				booking.getSlotTemplate() == null ? null : booking.getSlotTemplate().getId(),
				booking.getSlotDurationMinutes(),
				booking.getFixedSlotPrice(),
				booking.getStatus(),
				booking.getContactName(),
				booking.getContactPhone(),
				booking.getNotes(),
				booking.getCreatedAt(),
				booking.getUpdatedAt());
	}
}
