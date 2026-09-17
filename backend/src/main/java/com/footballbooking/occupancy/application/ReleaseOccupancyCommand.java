package com.footballbooking.occupancy.application;

import java.util.Objects;
import java.util.UUID;

import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceType;

public record ReleaseOccupancyCommand(
		UUID occupancyId,
		UUID sourceId,
		OccupancySourceType sourceType,
		OccupancySourceAggregate sourceAggregate,
		OccupancyActorType actorType,
		Long actorId,
		String reason,
		UUID correlationId) {

	public ReleaseOccupancyCommand {
		Objects.requireNonNull(occupancyId, "occupancyId");
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(sourceType, "sourceType");
		Objects.requireNonNull(sourceAggregate, "sourceAggregate");
		Objects.requireNonNull(actorType, "actorType");
		Objects.requireNonNull(correlationId, "correlationId");
		sourceAggregate.requireCompatible(sourceType);
		OccupancyCommandValidation.requireActor(actorType, actorId);
		reason = OccupancyCommandValidation.requireReason(reason);
	}
}
