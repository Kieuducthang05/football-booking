package com.footballbooking.pricing.domain;

public enum SlotAvailabilityStatus {
	AVAILABLE,
	BOOKED,
	BLOCKED,
	MAINTENANCE,
	CLOSED,
	UNAVAILABLE;

	public boolean canBePersistedAsOverride() {
		return this == AVAILABLE
				|| this == BLOCKED
				|| this == MAINTENANCE
				|| this == CLOSED;
	}
}
