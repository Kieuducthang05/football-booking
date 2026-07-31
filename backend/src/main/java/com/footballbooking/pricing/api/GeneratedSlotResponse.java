package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.LocalTime;

public record GeneratedSlotResponse(
		LocalTime startTime,
		LocalTime endTime,
		int durationMinutes,
		BigDecimal priceAmount,
		boolean bookable,
		int displayOrder) {
}
