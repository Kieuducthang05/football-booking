package com.footballbooking.occupancy.application;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.footballbooking.occupancy.domain.OccupancyReference;

public interface ReleaseOccupancyWork<R> {

	default Collection<OccupancyKey> lockKeys() {
		return List.of();
	}

	void lockAndReread();

	Optional<UUID> currentOccupancyId();

	void apply(OccupancyReference occupancyReference);

	R result();
}
