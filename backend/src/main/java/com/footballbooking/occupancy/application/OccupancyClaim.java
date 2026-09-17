package com.footballbooking.occupancy.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

public record OccupancyClaim(
		long fieldId,
		LocalDate bookingDate,
		Long slotPlanId,
		Long slotTemplateId,
		Instant startAt,
		Instant endAt) {

	public OccupancyClaim {
		if (fieldId < 1) {
			throw new IllegalArgumentException("Occupancy field id must be positive");
		}
		Objects.requireNonNull(bookingDate, "bookingDate");
		Objects.requireNonNull(startAt, "startAt");
		Objects.requireNonNull(endAt, "endAt");
		if (!startAt.isBefore(endAt)) {
			throw new IllegalArgumentException("Occupancy startAt must be before endAt");
		}
		if ((slotPlanId == null) != (slotTemplateId == null)) {
			throw new IllegalArgumentException(
					"Occupancy plan and template must be supplied together");
		}
	}

	public OccupancyKey key() {
		return new OccupancyKey(fieldId, bookingDate);
	}
}
