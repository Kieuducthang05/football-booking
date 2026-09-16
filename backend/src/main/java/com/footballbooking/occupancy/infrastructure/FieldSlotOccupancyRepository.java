package com.footballbooking.occupancy.infrastructure;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.occupancy.domain.FieldSlotOccupancy;
import com.footballbooking.occupancy.domain.OccupancySourceType;

import jakarta.persistence.LockModeType;

public interface FieldSlotOccupancyRepository extends JpaRepository<FieldSlotOccupancy, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT occupancy FROM FieldSlotOccupancy occupancy WHERE occupancy.id = :id")
	Optional<FieldSlotOccupancy> findByIdForUpdate(@Param("id") UUID id);

	List<FieldSlotOccupancy> findByFieldIdAndBookingDateOrderByStartAt(
			long fieldId,
			LocalDate bookingDate);

	Optional<FieldSlotOccupancy> findBySourceTypeAndSourceIdAndCorrelationId(
			OccupancySourceType sourceType,
			UUID sourceId,
			UUID correlationId);
}
