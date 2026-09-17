package com.footballbooking.occupancy.application;

import java.time.LocalDate;
import java.util.Objects;

public record OccupancyKey(long fieldId, LocalDate bookingDate)
		implements Comparable<OccupancyKey> {

	public OccupancyKey {
		if (fieldId < 1) {
			throw new IllegalArgumentException("Occupancy field id must be positive");
		}
		Objects.requireNonNull(bookingDate, "bookingDate");
	}

	@Override
	public int compareTo(OccupancyKey other) {
		int fieldComparison = Long.compare(fieldId, other.fieldId);
		return fieldComparison != 0
				? fieldComparison
				: bookingDate.compareTo(other.bookingDate);
	}
}
