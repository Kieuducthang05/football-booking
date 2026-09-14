package com.footballbooking.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

class BookingTemporalSnapshotTests {

	@Test
	void resolvesFixedSlotInLockedBusinessTimezoneAndSetsExactOnlineExpiry() {
		Instant createdAt = Instant.parse("2026-07-01T03:04:05Z");

		BookingTemporalSnapshot snapshot = BookingTemporalSnapshot.nativeOnlineFixedSlot(
				LocalDate.of(2026, 8, 1),
				LocalTime.of(18, 0),
				LocalTime.of(19, 0),
				createdAt);

		assertThat(snapshot.getStartAt()).isEqualTo(Instant.parse("2026-08-01T11:00:00Z"));
		assertThat(snapshot.getEndAt()).isEqualTo(Instant.parse("2026-08-01T12:00:00Z"));
		assertThat(snapshot.getExpiresAt()).isEqualTo(createdAt.plusSeconds(600));
		assertThat(snapshot.isExpiredAt(snapshot.getExpiresAt().minusNanos(1))).isFalse();
		assertThat(snapshot.isExpiredAt(snapshot.getExpiresAt())).isTrue();
		assertThat(snapshot.getProvenance()).isEqualTo(SnapshotProvenance.NATIVE);
	}

	@Test
	void ignoresJvmDefaultTimezoneWhenResolvingCanonicalInstants() {
		TimeZone previous = TimeZone.getDefault();
		try {
			TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
			BookingTemporalSnapshot snapshot = BookingTemporalSnapshot.nativeOnlineFixedSlot(
					LocalDate.of(2026, 1, 2),
					LocalTime.MIDNIGHT,
					LocalTime.of(1, 0),
					Instant.EPOCH);

			assertThat(snapshot.getStartAt()).isEqualTo(Instant.parse("2026-01-01T17:00:00Z"));
		}
		finally {
			TimeZone.setDefault(previous);
		}
	}

	@Test
	void usesHalfOpenIntervalsSoAdjacentSlotsDoNotOverlap() {
		LocalDate date = LocalDate.of(2026, 8, 1);
		BookingTemporalSnapshot first = BookingTemporalSnapshot.legacyDerivedExact(
				date, LocalTime.of(18, 0), LocalTime.of(19, 0));
		BookingTemporalSnapshot adjacent = BookingTemporalSnapshot.legacyDerivedExact(
				date, LocalTime.of(19, 0), LocalTime.of(20, 0));

		assertThat(first.overlaps(adjacent)).isFalse();
		assertThat(adjacent.overlaps(first)).isFalse();
	}

	@Test
	void rejectsInvalidRangesAndFailsClosedForUnknownLegacyIntervals() {
		LocalDate date = LocalDate.of(2026, 8, 1);
		assertThatThrownBy(() -> BookingTemporalSnapshot.legacyDerivedExact(
				date, LocalTime.of(19, 0), LocalTime.of(18, 0)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("startTime < endTime");

		BookingTemporalSnapshot unknown = BookingTemporalSnapshot.legacyUnknown();
		BookingTemporalSnapshot known = BookingTemporalSnapshot.legacyDerivedExact(
				date, LocalTime.of(18, 0), LocalTime.of(19, 0));
		assertThat(unknown.isAuthoritative()).isFalse();
		assertThatThrownBy(() -> unknown.overlaps(known))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("unknown booking interval");
		assertThatThrownBy(() -> unknown.isExpiredAt(Instant.EPOCH))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("no online hold expiry");
		assertThatThrownBy(() -> BookingTemporalSnapshot.legacyDerivedExact(
				LocalDate.of(1975, 6, 12), LocalTime.of(23, 30), LocalTime.of(23, 45)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("ambiguous or invalid");
	}
}
