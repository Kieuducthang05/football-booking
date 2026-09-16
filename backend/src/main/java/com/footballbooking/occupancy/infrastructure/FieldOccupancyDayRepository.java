package com.footballbooking.occupancy.infrastructure;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.occupancy.domain.FieldOccupancyDay;
import com.footballbooking.occupancy.domain.FieldOccupancyDayId;

import jakarta.persistence.LockModeType;

public interface FieldOccupancyDayRepository
		extends JpaRepository<FieldOccupancyDay, FieldOccupancyDayId> {

	@Modifying
	@Query(value = """
			INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
			VALUES (:fieldId, :bookingDate, :createdAt)
			ON CONFLICT (field_id, booking_date) DO NOTHING
			""", nativeQuery = true)
	int insertIfAbsent(
			@Param("fieldId") long fieldId,
			@Param("bookingDate") LocalDate bookingDate,
			@Param("createdAt") Instant createdAt);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT day FROM FieldOccupancyDay day WHERE day.id = :id")
	Optional<FieldOccupancyDay> findByIdForUpdate(@Param("id") FieldOccupancyDayId id);
}
