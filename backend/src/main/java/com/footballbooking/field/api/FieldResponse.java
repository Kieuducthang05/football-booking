package com.footballbooking.field.api;

import java.time.Instant;

import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.domain.FieldType;

public record FieldResponse(
		Long id,
		Long stadiumId,
		String name,
		FieldType fieldType,
		String surfaceType,
		Integer capacity,
		String description,
		FieldStatus status,
		Instant createdAt,
		Instant updatedAt) {

	public static FieldResponse from(Field field) {
		return new FieldResponse(
				field.getId(),
				field.getStadium().getId(),
				field.getName(),
				field.getFieldType(),
				field.getSurfaceType(),
				field.getCapacity(),
				field.getDescription(),
				field.getStatus(),
				field.getCreatedAt(),
				field.getUpdatedAt());
	}
}
