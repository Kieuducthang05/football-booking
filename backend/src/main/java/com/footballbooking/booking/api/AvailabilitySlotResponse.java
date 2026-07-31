package com.footballbooking.booking.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

import com.footballbooking.pricing.domain.SlotAvailabilityStatus;

public record AvailabilitySlotResponse(
		Long slotTemplateId,
		LocalDate bookingDate,
		LocalTime startTime,
		LocalTime endTime,
		int durationMinutes,
		BigDecimal priceAmount,
		SlotAvailabilityStatus status) {
}
