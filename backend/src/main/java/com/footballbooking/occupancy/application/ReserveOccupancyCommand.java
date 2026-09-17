package com.footballbooking.occupancy.application;

import java.util.Objects;
import java.util.UUID;

import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancySourceType;

public record ReserveOccupancyCommand(
		UUID occupancyId,
		UUID sourceId,
		OccupancySourceType sourceType,
		OccupancyActorType actorType,
		Long actorId,
		UUID correlationId) {

	public ReserveOccupancyCommand {
		Objects.requireNonNull(occupancyId, "occupancyId");
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(sourceType, "sourceType");
		Objects.requireNonNull(actorType, "actorType");
		Objects.requireNonNull(correlationId, "correlationId");
		OccupancyCommandValidation.requireActor(actorType, actorId);
	}
}
