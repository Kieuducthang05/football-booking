package com.footballbooking.booking.application;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.ArrayList;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingTransitionActor;
import com.footballbooking.booking.domain.SnapshotProvenance;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.occupancy.application.OccupancyKey;
import com.footballbooking.occupancy.application.UnifiedOccupancyCommandService;
import com.footballbooking.occupancy.domain.FieldOccupancyDayId;
import com.footballbooking.occupancy.domain.FieldSlotOccupancy;
import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.occupancy.infrastructure.FieldOccupancyDayRepository;
import com.footballbooking.occupancy.infrastructure.FieldSlotOccupancyRepository;
import com.footballbooking.occupancy.infrastructure.OccupancySourceGenerationRepository;

/** Called inside the transition transaction. Discovery reads scalars only. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class BookingCompletionBoundary {
	private final JdbcTemplate jdbc;
	private final BookingRepository bookings;
	private final FieldOccupancyDayRepository days;
	private final FieldSlotOccupancyRepository occupancies;
	private final OccupancySourceGenerationRepository generations;
	private final Duration lockTimeout;

	public BookingCompletionBoundary(JdbcTemplate jdbc, BookingRepository bookings,
			FieldOccupancyDayRepository days, FieldSlotOccupancyRepository occupancies,
			OccupancySourceGenerationRepository generations,
			@Value("${app.booking.completion.lock-timeout:5s}") Duration lockTimeout) {
		if (lockTimeout.toMillis() < 1) throw new IllegalArgumentException("Completion lock timeout must be positive");
		this.jdbc = jdbc; this.bookings = bookings; this.days = days;
		this.occupancies = occupancies; this.generations = generations;
		this.lockTimeout = lockTimeout;
	}

	public Booking lock(Long id, Long ownerId) {
		jdbc.queryForObject("SELECT set_config('lock_timeout', ?, true)", String.class,
				Long.toString(lockTimeout.toMillis()));
		var scopes = jdbc.query("""
				SELECT b.field_id, b.booking_date, b.occupancy_id, o.field_id occupancy_field, o.booking_date occupancy_date
				FROM bookings b JOIN fields f ON f.id = b.field_id JOIN stadiums s ON s.id = f.stadium_id
				LEFT JOIN field_slot_occupancies o ON o.id = b.occupancy_id
				WHERE b.id = ? AND (?::bigint IS NULL OR s.owner_id = ?)
				""", (rs, n) -> new Scope(rs.getLong(1), rs.getObject(2, LocalDate.class),
					rs.getObject(3, UUID.class), rs.getObject(4, Long.class), rs.getObject(5, LocalDate.class)), id, ownerId, ownerId);
		if (scopes.isEmpty()) throw new ResourceNotFoundException("Booking not found");
		Scope scope = scopes.getFirst();
		// Missing guard is evidence requiring review, never an implicit repair/upsert.
		if (ownerId == null || scope.occupancyId() != null) {
			var keys = new ArrayList<OccupancyKey>();
			keys.add(new OccupancyKey(scope.fieldId(), scope.date()));
			if (scope.occupancyField() != null) keys.add(new OccupancyKey(scope.occupancyField(), scope.occupancyDate()));
			for (var key : UnifiedOccupancyCommandService.sortedKeys(keys)) {
				days.findByIdForUpdate(new FieldOccupancyDayId(key.fieldId(), key.bookingDate()))
						.orElseThrow(() -> failure("BOOKING_COMPLETION_DAY_MISSING"));
			}
		}
		Booking booking = (ownerId == null ? bookings.findByIdForUpdate(id)
				: bookings.findOwnerOwnedByIdForUpdate(id, ownerId))
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		require(Objects.equals(scope.fieldId(), booking.getField().getId())
				&& Objects.equals(scope.date(), booking.getBookingDate())
				&& Objects.equals(scope.occupancyId(), booking.getOccupancyReference() == null
						? null : booking.getOccupancyReference().getOccupancyId()), "BOOKING_COMPLETION_SCOPE_CHANGED");
		return booking;
	}

	public FieldSlotOccupancy validateAndLockOccupancy(Booking booking, boolean legacyOwnerCommand) {
		require(booking.getTemporalSnapshot() != null && booking.getTemporalSnapshot().isAuthoritative()
				&& booking.getStartAt() != null && booking.getEndAt() != null,
				"BOOKING_TIME_REQUIRES_REVIEW");
		var ref = booking.getOccupancyReference();
		// Preserve the pre-existing manual legacy guard; never use it for auto-completion.
		if (legacyOwnerCommand && ref == null
				&& booking.getTemporalSnapshotProvenance() != SnapshotProvenance.NATIVE) return null;
		require(ref != null, "BOOKING_COMPLETION_OCCUPANCY_MISSING");
		require(!legacyOwnerCommand || ref.getSourceType() != OccupancySourceType.ONLINE_BOOKING,
				"BOOKING_STATUS_TRANSITION_NOT_ALLOWED");
		var occupancy = occupancies.findByIdForUpdate(ref.getOccupancyId())
				.orElseThrow(() -> failure("BOOKING_COMPLETION_OCCUPANCY_MISSING"));
		var generation = generations.findById(occupancy.getId())
				.orElseThrow(() -> failure("BOOKING_COMPLETION_GENERATION_MISSING"));
		require((ref.getSourceType() == OccupancySourceType.ONLINE_BOOKING
				|| ref.getSourceType() == OccupancySourceType.OFFLINE_BOOKING
				|| ref.getSourceType() == OccupancySourceType.LEGACY_BOOKING)
				&& occupancy.getSourceType() == ref.getSourceType()
				&& occupancy.getSourceId().equals(ref.getSourceId())
				&& occupancy.getField().getId().equals(booking.getField().getId())
				&& occupancy.getBookingDate().equals(booking.getBookingDate())
				&& occupancy.getStartAt().equals(booking.getStartAt())
				&& occupancy.getEndAt().equals(booking.getEndAt())
				&& Objects.equals(booking.getSlotTemplate() == null ? null : booking.getSlotTemplate().getId(),
						occupancy.getSlotTemplate() == null ? null : occupancy.getSlotTemplate().getId())
				&& generation.belongsTo(OccupancySourceAggregate.booking(booking.getId()))
				&& generation.getSourceId().equals(ref.getSourceId())
				&& generation.getSourceType() == ref.getSourceType(), "BOOKING_COMPLETION_OCCUPANCY_INCONSISTENT");
		if (booking.getStatus() == BookingStatus.COMPLETED) {
			require(booking.getCompletedAt() != null && !booking.getCompletedAt().isBefore(booking.getEndAt())
					&& !occupancy.isActive(), "BOOKING_COMPLETION_INCONSISTENT");
		}
		else require(occupancy.isActive(), "BOOKING_COMPLETION_OCCUPANCY_RELEASED");
		return occupancy;
	}

	public void release(FieldSlotOccupancy occupancy, Booking booking, BookingTransitionCommand command) {
		if (occupancy == null) return;
		boolean cancelled = command.targetStatus() == BookingStatus.CANCELLED;
		releaseAt(occupancy, booking, command, cancelled ? booking.getCancelledAt() : booking.getCompletedAt());
	}

	void releaseAt(FieldSlotOccupancy occupancy, Booking booking, BookingTransitionCommand command, java.time.Instant at) {
		String prefix = switch (command.targetStatus()) {
			case CANCELLED -> "BOOKING-CANCEL:";
			case COMPLETED -> "BOOKING-COMPLETION:";
			case EXPIRED -> "BOOKING-EXPIRY:";
			default -> throw new IllegalArgumentException("Not a release transition");
		};
		occupancy.release(at,
				command.actorType() == BookingTransitionActor.SYSTEM ? OccupancyActorType.SYSTEM : OccupancyActorType.USER,
				command.actor(), command.reason(), UUID.nameUUIDFromBytes(
						(prefix + booking.getId() + ":" + command.correlationId())
						.getBytes(StandardCharsets.UTF_8)));
		occupancies.flush();
	}

	private static void require(boolean condition, String code) { if (!condition) throw failure(code); }
	private static BusinessException failure(String code) {
		return new BusinessException(code, "Booking completion requires review or retry");
	}
	private record Scope(Long fieldId, LocalDate date, UUID occupancyId, Long occupancyField, LocalDate occupancyDate) {}
}
