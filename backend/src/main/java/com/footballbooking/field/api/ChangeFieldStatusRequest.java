package com.footballbooking.field.api;

import com.footballbooking.field.domain.FieldStatus;

import jakarta.validation.constraints.NotNull;

public record ChangeFieldStatusRequest(@NotNull FieldStatus status) {
}
