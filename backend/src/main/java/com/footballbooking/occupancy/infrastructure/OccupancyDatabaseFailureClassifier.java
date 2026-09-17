package com.footballbooking.occupancy.infrastructure;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Optional;
import java.util.Set;

import org.postgresql.util.PSQLException;

import com.footballbooking.occupancy.application.OccupancyFailureKind;

public final class OccupancyDatabaseFailureClassifier {

	private static final String DEADLOCK_DETECTED = "40P01";
	private static final String LOCK_NOT_AVAILABLE = "55P03";

	private OccupancyDatabaseFailureClassifier() {
	}

	public static Optional<OccupancyFailureKind> classify(Throwable exception) {
		Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		Throwable current = exception;
		while (current != null && visited.add(current)) {
			if (current instanceof PSQLException postgresException) {
				return switch (postgresException.getSQLState()) {
					case DEADLOCK_DETECTED -> Optional.of(OccupancyFailureKind.DEADLOCK);
					case LOCK_NOT_AVAILABLE -> Optional.of(OccupancyFailureKind.LOCK_TIMEOUT);
					default -> Optional.empty();
				};
			}
			current = current.getCause();
		}
		return Optional.empty();
	}
}
