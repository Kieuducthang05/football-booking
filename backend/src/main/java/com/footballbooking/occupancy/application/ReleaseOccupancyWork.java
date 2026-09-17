package com.footballbooking.occupancy.application;

import java.util.Optional;
import java.util.UUID;

import com.footballbooking.occupancy.domain.OccupancyReference;

public interface ReleaseOccupancyWork<R> {

	void lockAndReread();

	Optional<UUID> currentOccupancyId();

	void apply(OccupancyReference occupancyReference);

	R result();
}
