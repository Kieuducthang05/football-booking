package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import com.footballbooking.booking.application.BookingConflictService;

class BookingConflictServiceTests {

	@Test
	void overlapUsesStrictEdgesForPartialCoveringAndAdjacentRanges() {
		assertThat(BookingConflictService.overlaps(
				LocalTime.of(8, 0), LocalTime.of(10, 0),
				LocalTime.of(9, 0), LocalTime.of(11, 0)))
				.isTrue();
		assertThat(BookingConflictService.overlaps(
				LocalTime.of(8, 0), LocalTime.of(12, 0),
				LocalTime.of(9, 0), LocalTime.of(10, 0)))
				.isTrue();
		assertThat(BookingConflictService.overlaps(
				LocalTime.of(8, 0), LocalTime.of(9, 0),
				LocalTime.of(9, 0), LocalTime.of(10, 0)))
				.isFalse();
		assertThat(BookingConflictService.overlaps(
				LocalTime.of(10, 0), LocalTime.of(11, 0),
				LocalTime.of(9, 0), LocalTime.of(10, 0)))
				.isFalse();
	}
}
