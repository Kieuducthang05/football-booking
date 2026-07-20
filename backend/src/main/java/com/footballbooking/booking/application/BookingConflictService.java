package com.footballbooking.booking.application;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.stereotype.Service;

import com.footballbooking.booking.infrastructure.BookingAvailabilityRepository;
import com.footballbooking.booking.infrastructure.OccupiedBookingInterval;

@Service
public class BookingConflictService {

	private final BookingAvailabilityRepository bookingAvailabilityRepository;

	public BookingConflictService(BookingAvailabilityRepository bookingAvailabilityRepository) {
		this.bookingAvailabilityRepository = bookingAvailabilityRepository;
	}

	public List<OccupiedBookingInterval> findOccupyingIntervals(
			Long fieldId,
			LocalDate bookingDate,
			LocalTime requestedStart,
			LocalTime requestedEnd) {
		return bookingAvailabilityRepository.findOccupyingIntervals(
				fieldId,
				bookingDate,
				requestedStart,
				requestedEnd);
	}

	public static boolean overlaps(
			LocalTime existingStart,
			LocalTime existingEnd,
			LocalTime requestedStart,
			LocalTime requestedEnd) {
		return existingStart.isBefore(requestedEnd) && existingEnd.isAfter(requestedStart);
	}
}
