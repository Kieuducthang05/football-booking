package com.footballbooking.pricing.api;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateFieldSlotPlanRequest(
		@NotBlank @Size(max = 150) String name,
		@NotNull Integer durationMinutes,
		@NotNull Integer breakMinutes,
		@NotNull LocalTime windowStartTime,
		@NotNull LocalTime windowEndTime,
		@NotNull LocalDate effectiveFrom,
		LocalDate effectiveTo,
		@NotNull Set<DayOfWeek> days,
		@NotNull List<@NotNull @Valid FieldSlotTemplateRequest> slots,
		@NotNull Long version) {
}
