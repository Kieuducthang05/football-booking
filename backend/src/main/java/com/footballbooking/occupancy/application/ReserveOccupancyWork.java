package com.footballbooking.occupancy.application;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import com.footballbooking.occupancy.domain.OccupancyReference;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;

/**
 * Domain adapter executed inside the occupancy boundary transaction. Day guards
 * are locked before {@link #lockAndReread()} is invoked, so that method may
 * either lock an existing aggregate or locate-or-create one idempotently from
 * the command's stable source identity. The resulting database identity must
 * then be returned by {@link #sourceAggregate()}.
 */
public interface ReserveOccupancyWork<R> {

	Collection<OccupancyKey> lockKeys();

	void lockAndReread();

	OccupancySourceAggregate sourceAggregate();

	Optional<UUID> currentOccupancyId();

	OccupancyClaim authoritativeClaim();

	void apply(OccupancyReference occupancyReference);

	R result();
}
