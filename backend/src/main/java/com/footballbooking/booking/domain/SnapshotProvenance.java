package com.footballbooking.booking.domain;

public enum SnapshotProvenance {
	NATIVE,
	LEGACY_EXACT,
	LEGACY_DERIVED_EXACT,
	LEGACY_UNKNOWN;

	public boolean isAuthoritative() {
		return this != LEGACY_UNKNOWN;
	}
}
