package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotNull;

public record BulkUpdateSlotPriceRequest(
		List<Long> slotIds,
		@NotNull BigDecimal priceAmount,
		@NotNull Long version) {
}
