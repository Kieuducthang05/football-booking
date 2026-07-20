package com.footballbooking.field.api;

import com.footballbooking.field.domain.FieldType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UpsertFieldRequest(
		@NotBlank @Size(max = 150) String name,
		@NotNull FieldType fieldType,
		@Size(max = 100) String surfaceType,
		@Positive Integer capacity,
		@Size(max = 2000) String description) {
}
