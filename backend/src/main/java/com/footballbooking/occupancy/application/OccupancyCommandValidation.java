package com.footballbooking.occupancy.application;

import com.footballbooking.occupancy.domain.OccupancyActorType;

final class OccupancyCommandValidation {

	private OccupancyCommandValidation() {
	}

	static void requireActor(OccupancyActorType actorType, Long actorId) {
		if ((actorType == OccupancyActorType.USER) != (actorId != null)) {
			throw new IllegalArgumentException(
					"User occupancy actor requires an actor id and system actors forbid one");
		}
		if (actorId != null && actorId < 1) {
			throw new IllegalArgumentException("Occupancy actor id must be positive");
		}
	}

	static String requireReason(String reason) {
		if (reason == null || reason.isBlank()) {
			throw new IllegalArgumentException("Occupancy release reason is mandatory");
		}
		String normalized = reason.trim().replaceAll("\\s+", " ");
		if (normalized.length() > 500) {
			throw new IllegalArgumentException(
					"Occupancy release reason must not exceed 500 characters");
		}
		return normalized;
	}
}
