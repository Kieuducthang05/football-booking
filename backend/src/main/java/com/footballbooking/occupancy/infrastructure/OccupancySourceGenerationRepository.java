package com.footballbooking.occupancy.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.occupancy.domain.OccupancySourceGeneration;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;

public interface OccupancySourceGenerationRepository
		extends JpaRepository<OccupancySourceGeneration, UUID> {

	@Query(value = """
			SELECT COALESCE(MAX(generation_number), 0)
			FROM occupancy_source_generations
			WHERE booking_id = :bookingId
			""", nativeQuery = true)
	long maximumBookingGeneration(@Param("bookingId") long bookingId);

	@Query(value = """
			SELECT COALESCE(MAX(generation_number), 0)
			FROM occupancy_source_generations
			WHERE field_slot_override_id = :overrideId
			""", nativeQuery = true)
	long maximumOverrideGeneration(@Param("overrideId") long overrideId);

	default long nextGeneration(OccupancySourceAggregate aggregate) {
		return switch (aggregate.kind()) {
			case BOOKING -> maximumBookingGeneration(aggregate.id()) + 1;
			case FIELD_SLOT_OVERRIDE -> maximumOverrideGeneration(aggregate.id()) + 1;
		};
	}
}
