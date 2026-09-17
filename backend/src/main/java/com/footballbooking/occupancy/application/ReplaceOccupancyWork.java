package com.footballbooking.occupancy.application;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import com.footballbooking.occupancy.domain.OccupancyReference;

public interface ReplaceOccupancyWork<R> {

	Collection<OccupancyKey> lockKeys();

	void lockAndReread();

	Optional<UUID> currentOccupancyId();

	OccupancyClaim authoritativeReplacement();

	void apply(OccupancyReference expected, OccupancyReference replacement);

	R result();
}
