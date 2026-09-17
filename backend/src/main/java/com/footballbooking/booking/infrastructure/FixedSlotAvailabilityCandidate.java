package com.footballbooking.booking.infrastructure;

import java.time.Instant;

public record FixedSlotAvailabilityCandidate(
		Long slotTemplateId,
		Instant startAt,
		Instant endAt) {
}
