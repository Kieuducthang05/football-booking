package com.footballbooking.pricing.application;

import java.math.BigDecimal;
import java.time.LocalTime;

import com.footballbooking.pricing.domain.FieldSlotTemplate;

public record FixedSlotBookingSnapshot(
		FieldSlotTemplate slotTemplate,
		LocalTime startTime,
		LocalTime endTime,
		int durationMinutes,
		BigDecimal priceAmount) {
}
