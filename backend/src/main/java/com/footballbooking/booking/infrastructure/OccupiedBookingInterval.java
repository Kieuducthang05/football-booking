package com.footballbooking.booking.infrastructure;

import java.time.LocalTime;

public record OccupiedBookingInterval(LocalTime startTime, LocalTime endTime) {
}
