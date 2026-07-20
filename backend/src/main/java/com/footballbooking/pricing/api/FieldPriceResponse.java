package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import com.footballbooking.pricing.domain.FieldPrice;
import com.footballbooking.pricing.domain.FieldPriceStatus;

public record FieldPriceResponse(
		Long id,
		Long fieldId,
		DayOfWeek dayOfWeek,
		LocalTime startTime,
		LocalTime endTime,
		BigDecimal pricePerHour,
		LocalDate effectiveFrom,
		LocalDate effectiveTo,
		FieldPriceStatus status,
		Instant createdAt,
		Instant updatedAt) {

	public static FieldPriceResponse from(FieldPrice fieldPrice) {
		return new FieldPriceResponse(
				fieldPrice.getId(),
				fieldPrice.getField().getId(),
				fieldPrice.getDayOfWeek(),
				fieldPrice.getStartTime(),
				fieldPrice.getEndTime(),
				fieldPrice.getPricePerHour(),
				fieldPrice.getEffectiveFrom(),
				fieldPrice.getEffectiveTo(),
				fieldPrice.getStatus(),
				fieldPrice.getCreatedAt(),
				fieldPrice.getUpdatedAt());
	}
}
