package com.footballbooking.occupancy.infrastructure;

import java.time.LocalDate;

public interface OccupancyScopeProjection {

	long getFieldId();

	LocalDate getBookingDate();
}
