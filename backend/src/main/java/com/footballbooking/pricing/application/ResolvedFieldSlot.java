package com.footballbooking.pricing.application;

import java.math.BigDecimal;
import java.time.LocalTime;

import com.footballbooking.pricing.domain.SlotAvailabilityStatus;

public record ResolvedFieldSlot(
		Long slotTemplateId,
		LocalTime startTime,
		LocalTime endTime,
		int durationMinutes,
		BigDecimal priceAmount,
		SlotAvailabilityStatus templateStatus,
		SlotAvailabilityStatus businessStatus) {
}
