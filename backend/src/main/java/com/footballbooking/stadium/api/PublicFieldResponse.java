package com.footballbooking.stadium.api;

import java.math.BigDecimal;

import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;

public record PublicFieldResponse(
		Long id,
		String name,
		FieldType fieldType,
		String surfaceType,
		Integer capacity,
		String description,
		BigDecimal minPrice,
		BigDecimal maxPrice) {

	public static PublicFieldResponse from(Field field, BigDecimal minPrice, BigDecimal maxPrice) {
		return new PublicFieldResponse(
				field.getId(),
				field.getName(),
				field.getFieldType(),
				field.getSurfaceType(),
				field.getCapacity(),
				field.getDescription(),
				minPrice,
				maxPrice);
	}
}
