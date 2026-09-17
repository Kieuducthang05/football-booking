package com.footballbooking.occupancy.domain;

import java.util.Objects;

public record OccupancySourceAggregate(Kind kind, long id) {

	public OccupancySourceAggregate {
		Objects.requireNonNull(kind, "kind");
		if (id < 1) {
			throw new IllegalArgumentException("Occupancy source aggregate id must be positive");
		}
	}

	public static OccupancySourceAggregate booking(long bookingId) {
		return new OccupancySourceAggregate(Kind.BOOKING, bookingId);
	}

	public static OccupancySourceAggregate override(long overrideId) {
		return new OccupancySourceAggregate(Kind.FIELD_SLOT_OVERRIDE, overrideId);
	}

	public void requireCompatible(OccupancySourceType sourceType) {
		Objects.requireNonNull(sourceType, "sourceType");
		boolean compatible = switch (kind) {
			case BOOKING -> sourceType.isBookingSource();
			case FIELD_SLOT_OVERRIDE -> sourceType.isOverrideSource();
		};
		if (!compatible) {
			throw new IllegalArgumentException(
					"Occupancy source type is incompatible with its domain aggregate");
		}
	}

	public enum Kind {
		BOOKING,
		FIELD_SLOT_OVERRIDE
	}
}
