package com.footballbooking.pricing.application;

import java.math.BigDecimal;

public record BookingPriceSnapshot(
		Long fieldPriceId,
		BigDecimal unitPrice,
		BigDecimal totalPrice) {
}
