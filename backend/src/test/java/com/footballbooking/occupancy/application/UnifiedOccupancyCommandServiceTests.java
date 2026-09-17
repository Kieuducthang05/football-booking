package com.footballbooking.occupancy.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;

import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.occupancy.infrastructure.OccupancyDatabaseFailureClassifier;

class UnifiedOccupancyCommandServiceTests {

	@Test
	void sortsAndDeduplicatesMultiKeyLocksByFieldThenDate() {
		OccupancyKey field20 = new OccupancyKey(20, LocalDate.of(2035, 1, 1));
		OccupancyKey field10Later = new OccupancyKey(10, LocalDate.of(2035, 1, 2));
		OccupancyKey field10Earlier = new OccupancyKey(10, LocalDate.of(2035, 1, 1));

		assertThat(UnifiedOccupancyCommandService.sortedKeys(List.of(
				field20, field10Later, field10Earlier, field20)))
				.containsExactly(field10Earlier, field10Later, field20);
	}

	@Test
	void validatesAggregateActorAndReplacementIdentity() {
		OccupancySourceAggregate booking = OccupancySourceAggregate.booking(100);

		assertThatThrownBy(() -> booking.requireCompatible(OccupancySourceType.OWNER_BLOCK))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("incompatible");

		assertThatThrownBy(() -> new ReserveOccupancyCommand(
				UUID.randomUUID(), UUID.randomUUID(), OccupancySourceType.ONLINE_BOOKING,
				OccupancyActorType.USER, null, UUID.randomUUID()))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("actor id");

		UUID sameId = UUID.randomUUID();
		assertThatThrownBy(() -> new ReplaceOccupancyCommand(
				sameId, OccupancySourceType.ONLINE_BOOKING,
				sameId, UUID.randomUUID(), OccupancySourceType.ONLINE_BOOKING,
				booking, OccupancyActorType.SYSTEM, null, "move", UUID.randomUUID()))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("must differ");
	}

	@Test
	void normalizesReleaseReasonAndKeepsExplicitIdempotencyIdentity() {
		UUID correlationId = UUID.randomUUID();
		ReleaseOccupancyCommand command = new ReleaseOccupancyCommand(
				UUID.randomUUID(), UUID.randomUUID(), OccupancySourceType.OWNER_BLOCK,
				OccupancySourceAggregate.override(50), OccupancyActorType.SYSTEM, null,
				"  owner   removed block  ", correlationId);

		assertThat(command.reason()).isEqualTo("owner removed block");
		assertThat(command.correlationId()).isEqualTo(correlationId);
	}

	@Test
	void classifiesDeadlockAndLockTimeoutWithoutTreatingOtherFailuresAsEither() {
		assertThat(OccupancyDatabaseFailureClassifier.classify(postgres("40P01")))
				.contains(OccupancyFailureKind.DEADLOCK);
		assertThat(OccupancyDatabaseFailureClassifier.classify(
				new IllegalStateException("wrapped", postgres("55P03"))))
				.contains(OccupancyFailureKind.LOCK_TIMEOUT);
		assertThat(OccupancyDatabaseFailureClassifier.classify(postgres("23505")))
				.isEmpty();
	}

	private PSQLException postgres(String sqlState) {
		PSQLException exception = mock(PSQLException.class);
		when(exception.getSQLState()).thenReturn(sqlState);
		return exception;
	}
}
