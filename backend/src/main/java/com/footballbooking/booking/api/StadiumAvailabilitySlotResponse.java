package com.footballbooking.booking.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record StadiumAvailabilitySlotResponse(
		LocalDate bookingDate,
		LocalTime startTime,
		LocalTime endTime,
		int durationMinutes,
		BigDecimal minPrice,
		BigDecimal maxPrice,
		List<AvailableFieldSlotResponse> availableFields) {

	public StadiumAvailabilitySlotResponse {
		availableFields = List.copyOf(availableFields);
	}
}
