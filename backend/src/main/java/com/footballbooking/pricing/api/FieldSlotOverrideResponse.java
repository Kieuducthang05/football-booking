package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.footballbooking.pricing.domain.FieldSlotOverride;
import com.footballbooking.pricing.domain.SlotAvailabilityStatus;
import com.footballbooking.pricing.domain.SlotOverrideScope;

public record FieldSlotOverrideResponse(
		Long id,
		Long fieldId,
		LocalDate specificDate,
		SlotOverrideScope scope,
		Long slotTemplateId,
		SlotAvailabilityStatus availabilityStatus,
		BigDecimal overridePrice,
		String reason,
		long version) {

	public static FieldSlotOverrideResponse from(FieldSlotOverride override) {
		return new FieldSlotOverrideResponse(
				override.getId(),
				override.getField().getId(),
				override.getSpecificDate(),
				override.getScope(),
				override.getSlotTemplate() == null ? null : override.getSlotTemplate().getId(),
				override.getAvailabilityStatus(),
				override.getOverridePrice(),
				override.getReason(),
				override.getVersion());
	}
}
