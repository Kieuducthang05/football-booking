package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.LocalTime;

import jakarta.validation.constraints.NotNull;

public record GenerateSlotPreviewRequest(
		@NotNull LocalTime windowStartTime,
		@NotNull LocalTime windowEndTime,
		@NotNull Integer durationMinutes,
		@NotNull Integer breakMinutes,
		@NotNull BigDecimal defaultPrice) {
}
