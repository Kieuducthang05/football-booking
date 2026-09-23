package com.footballbooking.booking.application;

record BookingTransitionFacts(
		boolean verifiedOnlinePayment,
		boolean hasPaidPayment,
		boolean hasOfflineCashPayment) {

	static BookingTransitionFacts none() {
		return new BookingTransitionFacts(false, false, false);
	}
}
