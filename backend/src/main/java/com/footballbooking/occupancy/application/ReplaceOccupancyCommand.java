package com.footballbooking.occupancy.application;

import java.util.Objects;
import java.util.UUID;

import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceType;

public record ReplaceOccupancyCommand(
		UUID expectedOccupancyId,
		OccupancySourceType expectedSourceType,
		UUID replacementOccupancyId,
		UUID sourceId,
		OccupancySourceType replacementSourceType,
		OccupancySourceAggregate sourceAggregate,
		OccupancyActorType actorType,
		Long actorId,
		String releaseReason,
		UUID correlationId) {

	public ReplaceOccupancyCommand {
		Objects.requireNonNull(expectedOccupancyId, "expectedOccupancyId");
		Objects.requireNonNull(expectedSourceType, "expectedSourceType");
		Objects.requireNonNull(replacementOccupancyId, "replacementOccupancyId");
		Objects.requireNonNull(sourceId, "sourceId");
		Objects.requireNonNull(replacementSourceType, "replacementSourceType");
		Objects.requireNonNull(sourceAggregate, "sourceAggregate");
		Objects.requireNonNull(actorType, "actorType");
		Objects.requireNonNull(correlationId, "correlationId");
		if (expectedOccupancyId.equals(replacementOccupancyId)) {
			throw new IllegalArgumentException(
					"Replacement occupancy id must differ from the expected occupancy id");
		}
		sourceAggregate.requireCompatible(expectedSourceType);
		sourceAggregate.requireCompatible(replacementSourceType);
		OccupancyCommandValidation.requireActor(actorType, actorId);
		releaseReason = OccupancyCommandValidation.requireReason(releaseReason);
	}
}
