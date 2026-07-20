package com.footballbooking.booking.infrastructure;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BookingAvailabilityRepository {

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
}
