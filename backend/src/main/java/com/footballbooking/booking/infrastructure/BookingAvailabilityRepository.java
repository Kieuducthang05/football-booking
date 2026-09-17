package com.footballbooking.booking.infrastructure;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BookingAvailabilityRepository {

	private static final String CANONICAL_AVAILABILITY_SQL = """
			WITH candidate_slots(slot_template_id, start_at, end_at) AS (
			    VALUES %s
			)
			SELECT candidate.slot_template_id
			FROM candidate_slots candidate
			WHERE CASE
			    WHEN EXISTS (
			        SELECT 1
			        FROM field_slot_occupancies occupancy
			        WHERE occupancy.field_id = ?
			          AND occupancy.booking_date = ?
			          AND occupancy.slot_template_id = candidate.slot_template_id
			          AND occupancy.released_at IS NULL
			    ) THEN FALSE
			    ELSE NOT EXISTS (
			        SELECT 1
			        FROM field_slot_occupancies occupancy
			        WHERE occupancy.field_id = ?
			          AND occupancy.released_at IS NULL
			          AND occupancy.occupied_during
			              && tstzrange(candidate.start_at, candidate.end_at, '[)')
			    )
			END
			ORDER BY candidate.start_at, candidate.slot_template_id
			""";

	private static final String OCCUPYING_INTERVALS_SQL = """
			SELECT booking.start_time, booking.end_time
			FROM bookings booking
			WHERE booking.field_id = ?
			  AND booking.booking_date = ?
			  AND booking.status IN ('PENDING_PAYMENT', 'PENDING_CONFIRMATION', 'CONFIRMED')
			  AND booking.start_time < ?
			  AND booking.end_time > ?
			ORDER BY booking.start_time
			""";

	private final JdbcTemplate jdbcTemplate;

	public BookingAvailabilityRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	/**
	 * Returns the configured candidate template ids that remain available under
	 * the canonical active occupancy ledger. Exact fixed-slot identity is only a
	 * blocking fast path; every candidate not blocked by that path is still
	 * checked by the authoritative half-open range anti-join.
	 */
	public Set<Long> findAvailableCanonicalSlotTemplateIds(
			Long fieldId,
			LocalDate bookingDate,
			List<FixedSlotAvailabilityCandidate> candidates) {
		if (candidates.isEmpty()) {
			return Set.of();
		}

		StringJoiner values = new StringJoiner(", ");
		List<Object> parameters = new ArrayList<>(candidates.size() * 3 + 3);
		for (FixedSlotAvailabilityCandidate candidate : candidates) {
			validateCandidate(candidate);
			values.add("(?, CAST(? AS TIMESTAMPTZ), CAST(? AS TIMESTAMPTZ))");
			parameters.add(candidate.slotTemplateId());
			parameters.add(Timestamp.from(candidate.startAt()));
			parameters.add(Timestamp.from(candidate.endAt()));
		}
		parameters.add(fieldId);
		parameters.add(bookingDate);
		parameters.add(fieldId);

		return new LinkedHashSet<>(jdbcTemplate.query(
				CANONICAL_AVAILABILITY_SQL.formatted(values),
				(resultSet, rowNumber) -> resultSet.getLong("slot_template_id"),
				parameters.toArray()));
	}

	public List<OccupiedBookingInterval> findOccupyingIntervals(
			Long fieldId,
			LocalDate bookingDate,
			LocalTime requestedStart,
			LocalTime requestedEnd) {
		return jdbcTemplate.query(
				OCCUPYING_INTERVALS_SQL,
				(resultSet, rowNumber) -> new OccupiedBookingInterval(
						resultSet.getObject("start_time", LocalTime.class),
						resultSet.getObject("end_time", LocalTime.class)),
				fieldId,
				bookingDate,
				requestedEnd,
				requestedStart);
	}

	private void validateCandidate(FixedSlotAvailabilityCandidate candidate) {
		if (candidate == null
				|| candidate.slotTemplateId() == null
				|| candidate.startAt() == null
				|| candidate.endAt() == null
				|| !candidate.startAt().isBefore(candidate.endAt())) {
			throw new IllegalArgumentException("Availability candidate must have a fixed template and startAt < endAt");
		}
	}
}
