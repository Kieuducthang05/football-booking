package com.footballbooking.booking.infrastructure;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.booking.domain.Booking;

import jakarta.persistence.LockModeType;

public interface BookingRepository extends JpaRepository<Booking, Long> {

	List<Booking> findAllByCustomerIdOrderByCreatedAtDesc(Long customerId);

	Optional<Booking> findByIdAndCustomerId(Long id, Long customerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select booking from Booking booking where booking.id = :id and booking.customer.id = :customerId")
	Optional<Booking> findOwnedByIdForUpdate(
			@Param("id") Long id,
			@Param("customerId") Long customerId);
}
