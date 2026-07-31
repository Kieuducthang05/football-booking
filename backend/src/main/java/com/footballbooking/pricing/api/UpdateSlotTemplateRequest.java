package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.LocalTime;

import jakarta.validation.constraints.NotNull;

public record UpdateSlotTemplateRequest(
		@NotNull LocalTime startTime,
		@NotNull BigDecimal priceAmount,
		boolean bookable,
		@NotNull Long planVersion,
		@NotNull Long slotVersion) {
}
