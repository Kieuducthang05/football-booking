package com.footballbooking.booking.api;

import java.math.BigDecimal;
import java.time.LocalTime;

public record AvailabilitySlotResponse(
		LocalTime startTime,
		LocalTime endTime,
		BigDecimal unitPrice,
		BigDecimal totalPrice) {
}
