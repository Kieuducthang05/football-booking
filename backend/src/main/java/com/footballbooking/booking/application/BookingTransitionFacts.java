package com.footballbooking.booking.application;

record BookingTransitionFacts(
		boolean verifiedOnlinePayment,
		boolean hasPaidPayment,
		boolean hasOfflineCashPayment,
		boolean appliedMockPayment) {

	BookingTransitionFacts(boolean verified, boolean paid, boolean cash) {
		this(verified, paid, cash, false);
	}

	static BookingTransitionFacts none() {
		return new BookingTransitionFacts(false, false, false);
	}
}
