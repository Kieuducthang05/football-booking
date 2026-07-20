package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

import com.footballbooking.pricing.domain.FieldPriceStatus;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

public record UpsertFieldPriceRequest(
		@NotNull DayOfWeek dayOfWeek,
		@NotNull LocalTime startTime,
		@NotNull LocalTime endTime,
		@NotNull @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal pricePerHour,
		@NotNull LocalDate effectiveFrom,
		LocalDate effectiveTo,
		@NotNull FieldPriceStatus status) {
}
