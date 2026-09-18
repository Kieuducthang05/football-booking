package com.footballbooking.booking.application;

import java.util.Objects;

import com.footballbooking.booking.api.BookingResponse;

public record OnlineBookingCreateResult(BookingResponse booking, boolean replayed) {

	public OnlineBookingCreateResult {
		Objects.requireNonNull(booking, "booking");
	}

	public static OnlineBookingCreateResult created(BookingResponse booking) {
		return new OnlineBookingCreateResult(booking, false);
	}

	public static OnlineBookingCreateResult replayed(BookingResponse booking) {
		return new OnlineBookingCreateResult(booking, true);
	}
}
