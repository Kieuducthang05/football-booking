package com.footballbooking.pricing.api;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CopySlotPlanRequest(
		@NotNull @Positive Long targetFieldId,
		@NotBlank @Size(max = 150) String name,
		@NotNull LocalDate effectiveFrom,
		LocalDate effectiveTo,
		Set<DayOfWeek> days) {
}
