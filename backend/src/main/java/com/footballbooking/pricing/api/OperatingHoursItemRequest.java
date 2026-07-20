package com.footballbooking.pricing.api;

import java.time.DayOfWeek;
import java.time.LocalTime;

import jakarta.validation.constraints.NotNull;

public record OperatingHoursItemRequest(
		@NotNull DayOfWeek dayOfWeek,
		LocalTime openTime,
		LocalTime closeTime,
		@NotNull Boolean closed) {
}
