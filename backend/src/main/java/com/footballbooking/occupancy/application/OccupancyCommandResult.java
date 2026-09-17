package com.footballbooking.occupancy.application;

import java.util.Objects;
import java.util.UUID;

public record OccupancyCommandResult<R>(
		UUID occupancyId,
		OccupancyCommandOutcome outcome,
		R domainResult) {

	public OccupancyCommandResult {
		Objects.requireNonNull(occupancyId, "occupancyId");
		Objects.requireNonNull(outcome, "outcome");
	}
}
