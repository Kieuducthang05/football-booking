package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.LocalTime;

import jakarta.validation.constraints.NotNull;

public record FieldSlotTemplateRequest(
		@NotNull LocalTime startTime,
		@NotNull BigDecimal priceAmount,
		boolean bookable,
		int displayOrder) {
}
