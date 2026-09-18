package com.footballbooking.booking.infrastructure;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;

import jakarta.persistence.LockModeType;

public interface BookingRepository extends JpaRepository<Booking, Long>, JpaSpecificationExecutor<Booking> {

	@EntityGraph(attributePaths = {
			"customer",
			"field",
			"field.stadium",
			"field.stadium.owner",
			"slotTemplate",
			"cancellationPolicySnapshotTiers"
	})
	@Query("""
			select distinct booking
			from Booking booking
			where booking.customer.id = :customerId
			  and booking.createCommandKey = :commandKey
			""")
	Optional<Booking> findByCustomerIdAndCreateCommandKey(
			@Param("customerId") Long customerId,
			@Param("commandKey") UUID commandKey);

	@EntityGraph(attributePaths = {
			"customer",
			"field",
			"field.stadium",
			"field.stadium.owner",
			"slotTemplate",
			"cancellationPolicySnapshotTiers"
	})
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select distinct booking
			from Booking booking
			where booking.customer.id = :customerId
			  and booking.createCommandKey = :commandKey
			""")
	Optional<Booking> findByCustomerIdAndCreateCommandKeyForUpdate(
			@Param("customerId") Long customerId,
			@Param("commandKey") UUID commandKey);

	List<Booking> findAllByCustomerIdOrderByCreatedAtDesc(Long customerId);

	Optional<Booking> findByIdAndCustomerId(Long id, Long customerId);

	boolean existsBySlotTemplatePlanId(Long planId);

	@Query(
			value = """
					select booking
					from Booking booking
					join fetch booking.customer
					join fetch booking.field field
					join fetch field.stadium stadium
					where stadium.owner.id = :ownerId
					  and (:stadiumId is null or stadium.id = :stadiumId)
					  and (:fieldId is null or field.id = :fieldId)
					  and (:bookingDate is null or booking.bookingDate = :bookingDate)
					  and (:status is null or booking.status = :status)
					""",
			countQuery = """
					select count(booking)
					from Booking booking
					join booking.field field
					join field.stadium stadium
					where stadium.owner.id = :ownerId
					  and (:stadiumId is null or stadium.id = :stadiumId)
					  and (:fieldId is null or field.id = :fieldId)
					  and (:bookingDate is null or booking.bookingDate = :bookingDate)
					  and (:status is null or booking.status = :status)
					""")
	Page<Booking> searchOwnedBookings(
			@Param("ownerId") Long ownerId,
			@Param("stadiumId") Long stadiumId,
			@Param("fieldId") Long fieldId,
			@Param("bookingDate") LocalDate bookingDate,
			@Param("status") BookingStatus status,
			Pageable pageable);

	@Query("""
			select booking
			from Booking booking
			join fetch booking.customer
			join fetch booking.field field
			join fetch field.stadium stadium
			where booking.id = :id and stadium.owner.id = :ownerId
			""")
	Optional<Booking> findOwnedById(
			@Param("id") Long id,
			@Param("ownerId") Long ownerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select booking
			from Booking booking
			join fetch booking.customer
			join fetch booking.field field
			join fetch field.stadium stadium
			where booking.id = :id and stadium.owner.id = :ownerId
			""")
	Optional<Booking> findOwnerOwnedByIdForUpdate(
			@Param("id") Long id,
			@Param("ownerId") Long ownerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select booking from Booking booking where booking.id = :id and booking.customer.id = :customerId")
	Optional<Booking> findOwnedByIdForUpdate(
			@Param("id") Long id,
			@Param("customerId") Long customerId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("""
			select booking
			from Booking booking
			join fetch booking.customer
			join fetch booking.field field
			join fetch field.stadium stadium
			join fetch stadium.owner
			where booking.id = :id
			""")
	Optional<Booking> findByIdForUpdate(@Param("id") Long id);
}
