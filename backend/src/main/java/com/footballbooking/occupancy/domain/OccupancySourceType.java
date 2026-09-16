package com.footballbooking.occupancy.domain;

public enum OccupancySourceType {
	ONLINE_BOOKING,
	OFFLINE_BOOKING,
	OWNER_BLOCK,
	CLOSURE,
	LEGACY_BOOKING,
	LEGACY_QUARANTINE;

	public boolean isBookingSource() {
		return this == ONLINE_BOOKING || this == OFFLINE_BOOKING || this == LEGACY_BOOKING;
	}

	public boolean isOverrideSource() {
		return this == OWNER_BLOCK || this == CLOSURE;
	}

	public boolean requiresFixedSlot() {
		return this == ONLINE_BOOKING || this == OFFLINE_BOOKING || this == OWNER_BLOCK;
	}

	public boolean allowsRangeWithoutTemplate() {
		return this == CLOSURE || this == LEGACY_BOOKING || this == LEGACY_QUARANTINE;
	}
}
