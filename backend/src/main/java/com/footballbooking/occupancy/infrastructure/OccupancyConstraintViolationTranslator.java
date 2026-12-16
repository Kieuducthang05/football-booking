package com.footballbooking.occupancy.infrastructure;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import org.postgresql.util.PSQLException;

public final class OccupancyConstraintViolationTranslator {

	public static final String ACTIVE_SLOT_CONSTRAINT =
			"ux_field_slot_occupancies_active_slot";
	public static final String ACTIVE_RANGE_CONSTRAINT =
			"ex_field_slot_occupancies_active_range";
	public static final String LEGACY_BOOKING_ACTIVE_SLOT_CONSTRAINT =
			"ux_bookings_active_fixed_slot";

	private OccupancyConstraintViolationTranslator() {
	}

	public static boolean isMissingDayField(Throwable cause) {
		return cause instanceof PSQLException error
				&& "23503".equals(error.getSQLState())
				&& error.getServerErrorMessage() != null
				&& "fk_field_occupancy_days_field".equals(error.getServerErrorMessage().getConstraint());
	}

	public static boolean isOccupancyConflict(Throwable exception) {
		Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
		Throwable current = exception;
		while (current != null && visited.add(current)) {
			if (current instanceof PSQLException postgresException
					&& postgresException.getServerErrorMessage() != null) {
				String sqlState = postgresException.getSQLState();
				String constraint = postgresException.getServerErrorMessage().getConstraint();
				return ("23505".equals(sqlState)
						&& (ACTIVE_SLOT_CONSTRAINT.equals(constraint)
								|| LEGACY_BOOKING_ACTIVE_SLOT_CONSTRAINT.equals(constraint)))
						|| ("23P01".equals(sqlState)
								&& ACTIVE_RANGE_CONSTRAINT.equals(constraint));
			}
			current = current.getCause();
		}
		return false;
	}
}
