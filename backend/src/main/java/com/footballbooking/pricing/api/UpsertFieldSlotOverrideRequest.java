package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.footballbooking.pricing.domain.SlotAvailabilityStatus;
import com.footballbooking.pricing.domain.SlotOverrideScope;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpsertFieldSlotOverrideRequest(
		@NotNull LocalDate specificDate,
		@NotNull SlotOverrideScope scope,
		Long slotTemplateId,
		@NotNull SlotAvailabilityStatus availabilityStatus,
		BigDecimal overridePrice,
		@Size(max = 500) String reason) {
}
