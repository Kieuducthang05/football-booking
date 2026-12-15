package com.footballbooking.payment.domain;

public enum PaymentMethod {
	CASH,
	BANK_TRANSFER,
	VNPAY,
	MOMO,
	MOCK;

	public boolean isOnline() {
		return this != CASH;
	}

	public PaymentProvider provider() {
		return switch (this) {
			case MOCK -> PaymentProvider.MOCK;
			case CASH -> null;
			case BANK_TRANSFER -> PaymentProvider.BANK_TRANSFER;
			case VNPAY -> PaymentProvider.VNPAY;
			case MOMO -> PaymentProvider.MOMO;
		};
	}
}
