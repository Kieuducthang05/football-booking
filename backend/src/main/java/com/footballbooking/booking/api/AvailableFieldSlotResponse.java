package com.footballbooking.booking.api;

import java.math.BigDecimal;

import com.footballbooking.field.domain.FieldType;

public record AvailableFieldSlotResponse(
		Long fieldId,
		String fieldName,
		FieldType fieldType,
		Long slotTemplateId,
		BigDecimal priceAmount) {
}
